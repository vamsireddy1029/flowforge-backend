package com.flowforge.redis;

import com.flowforge.dto.response.WorkflowResponse;
import com.flowforge.dto.response.WorkflowStepResponse;
import com.flowforge.exception.ResourceNotFoundException;
import com.flowforge.mapper.WorkflowMapper;
import com.flowforge.repository.WorkflowRepository;
import com.flowforge.repository.WorkflowStepRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Read-through cache for workflow definitions. Lives in its own bean so the {@link Cacheable} proxy is used
 * (self-invocation would bypass it). Authorization is NOT cached: callers check team membership on every call.
 * Never used by the execution engine, which always reads SQL Server.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WorkflowCache {

    private final WorkflowRepository workflowRepository;
    private final WorkflowStepRepository stepRepository;
    private final WorkflowMapper mapper;

    @Cacheable(cacheNames = CacheNames.WORKFLOWS, key = "#id")
    @Transactional(readOnly = true)
    public WorkflowResponse getWorkflow(Long id) {
        log.debug("Cache MISS workflows::{} -> loading from SQL Server", id);
        return workflowRepository.findById(id).map(mapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Workflow not found: " + id));
    }

    @Cacheable(cacheNames = CacheNames.WORKFLOW_STEPS, key = "#workflowId")
    @Transactional(readOnly = true)
    public List<WorkflowStepResponse> getSteps(Long workflowId) {
        log.debug("Cache MISS workflowSteps::{} -> loading from SQL Server", workflowId);
        // ArrayList (not List.toList()) so the JSON type information can be restored from Redis
        return new ArrayList<>(stepRepository.findByWorkflowIdOrderByStepOrderAscIdAsc(workflowId).stream()
                .map(s -> mapper.toResponse(s, workflowId)).toList());
    }
}
