package com.flowforge.service.impl;

import com.flowforge.config.FlowForgeProperties;
import com.flowforge.dto.request.ExecuteWorkflowRequest;
import com.flowforge.dto.response.ExecutionLogResponse;
import com.flowforge.dto.response.ExecutionResponse;
import com.flowforge.dto.response.PageResponse;
import com.flowforge.entity.Workflow;
import com.flowforge.entity.WorkflowExecution;
import com.flowforge.enums.ExecutionStatus;
import com.flowforge.enums.WorkflowStatus;
import com.flowforge.exception.BadRequestException;
import com.flowforge.exception.ResourceNotFoundException;
import com.flowforge.kafka.WorkflowExecutionEvent;
import com.flowforge.mapper.ExecutionMapper;
import com.flowforge.mapper.JsonHelper;
import com.flowforge.redis.CacheNames;
import com.flowforge.redis.RedisCacheService;
import com.flowforge.repository.*;
import com.flowforge.security.UserPrincipal;
import com.flowforge.service.AccessControlService;
import com.flowforge.service.OutboxService;
import com.flowforge.service.WorkflowExecutionService;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * API side of executions. It only creates/updates the execution row and writes the outbox message in ONE
 * transaction; the actual work happens later in the Kafka consumer.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WorkflowExecutionServiceImpl implements WorkflowExecutionService {

    private final WorkflowRepository workflowRepository;
    private final WorkflowStepRepository stepRepository;
    private final WorkflowExecutionRepository executionRepository;
    private final ExecutionLogRepository logRepository;
    private final UserRepository userRepository;
    private final AccessControlService access;
    private final OutboxService outboxService;
    private final RedisCacheService redis;
    private final ExecutionMapper mapper;
    private final JsonHelper json;
    private final FlowForgeProperties props;

    @Override
    @Transactional
    public ExecutionResponse execute(Long workflowId, ExecuteWorkflowRequest request, UserPrincipal caller) {
        // always read the workflow from SQL Server (source of truth), never from the cache
        Workflow workflow = workflowRepository.findById(workflowId)
                .orElseThrow(() -> new ResourceNotFoundException("Workflow not found: " + workflowId));
        access.requireMember(caller, workflow.getTeam().getId());
        if (workflow.getStatus() != WorkflowStatus.ACTIVE) {
            throw new BadRequestException("Workflow must be ACTIVE to be executed (current status: " + workflow.getStatus() + ")");
        }
        if (stepRepository.countByWorkflowId(workflowId) == 0) {
            throw new BadRequestException("Workflow has no steps");
        }
        WorkflowExecution execution = executionRepository.save(WorkflowExecution.builder()
                .workflow(workflow).triggeredBy(userRepository.getReferenceById(caller.getId()))
                .status(ExecutionStatus.PENDING).retryCount(0)
                .inputPayload(request == null || request.getPayload() == null ? null : json.toJson(request.getPayload()))
                .build());
        outboxService.enqueue(eventFor(execution, caller.getId()));
        redis.clear(CacheNames.ANALYTICS);
        log.info("Execution {} created (PENDING) for workflow {} by user {}", execution.getId(), workflowId, caller.getId());
        return mapper.toResponse(execution);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ExecutionResponse> list(UserPrincipal caller, Long workflowId, ExecutionStatus status, Pageable pageable) {
        if (workflowId != null) {
            Workflow w = workflowRepository.findById(workflowId)
                    .orElseThrow(() -> new ResourceNotFoundException("Workflow not found: " + workflowId));
            access.requireMember(caller, w.getTeam().getId());
        }
        List<Long> teams = access.visibleTeamIds(caller);
        Specification<WorkflowExecution> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(root.get("workflow").get("team").get("id").in(teams));
            if (workflowId != null) {
                p.add(cb.equal(root.get("workflow").get("id"), workflowId));
            }
            if (status != null) {
                p.add(cb.equal(root.get("status"), status));
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
        return PageResponse.of(executionRepository.findAll(spec, pageable), mapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public ExecutionResponse get(Long executionId, UserPrincipal caller) {
        return mapper.toResponse(findAuthorized(executionId, caller));
    }

    @Override
    @Transactional
    public ExecutionResponse retry(Long executionId, UserPrincipal caller) {
        WorkflowExecution execution = findAuthorized(executionId, caller);
        if (execution.getStatus() != ExecutionStatus.FAILED) {
            throw new BadRequestException("Only FAILED executions can be retried (current status: " + execution.getStatus() + ")");
        }
        if (execution.getRetryCount() >= props.getExecution().getMaxRetries()) {
            throw new BadRequestException("Maximum number of retries (" + props.getExecution().getMaxRetries() + ") reached");
        }
        if (execution.getWorkflow().getStatus() != WorkflowStatus.ACTIVE) {
            throw new BadRequestException("Workflow must be ACTIVE to retry an execution");
        }
        // atomic FAILED -> PENDING: two concurrent retry calls cannot both succeed
        if (executionRepository.reopenForRetry(executionId, props.getExecution().getMaxRetries()) == 0) {
            throw new BadRequestException("Execution can no longer be retried (it was already retried)");
        }
        WorkflowExecution reopened = executionRepository.findById(executionId).orElseThrow();
        outboxService.enqueue(eventFor(reopened, caller.getId()));
        redis.clear(CacheNames.ANALYTICS);
        log.info("Execution {} retry #{} requested by user {}", executionId, reopened.getRetryCount(), caller.getId());
        return mapper.toResponse(reopened);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ExecutionLogResponse> logs(Long executionId, UserPrincipal caller, Pageable pageable) {
        findAuthorized(executionId, caller);
        return PageResponse.of(logRepository.findByExecutionId(executionId, pageable), mapper::toResponse);
    }

    private WorkflowExecution findAuthorized(Long executionId, UserPrincipal caller) {
        WorkflowExecution execution = executionRepository.findById(executionId)
                .orElseThrow(() -> new ResourceNotFoundException("Execution not found: " + executionId));
        access.requireMember(caller, execution.getWorkflow().getTeam().getId());
        return execution;
    }

    private WorkflowExecutionEvent eventFor(WorkflowExecution e, Long userId) {
        return WorkflowExecutionEvent.builder().eventId(UUID.randomUUID().toString()).executionId(e.getId())
                .workflowId(e.getWorkflow().getId()).triggeredBy(userId).attempt(e.getRetryCount())
                .occurredAt(LocalDateTime.now()).build();
    }
}
