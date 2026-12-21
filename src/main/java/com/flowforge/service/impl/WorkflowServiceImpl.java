package com.flowforge.service.impl;

import com.flowforge.dto.request.WorkflowRequest;
import com.flowforge.dto.response.PageResponse;
import com.flowforge.dto.response.WorkflowResponse;
import com.flowforge.entity.Team;
import com.flowforge.entity.Workflow;
import com.flowforge.entity.WorkflowStep;
import com.flowforge.enums.WorkflowStatus;
import com.flowforge.exception.BadRequestException;
import com.flowforge.exception.ForbiddenException;
import com.flowforge.exception.ResourceNotFoundException;
import com.flowforge.mapper.WorkflowMapper;
import com.flowforge.redis.CacheNames;
import com.flowforge.redis.RedisCacheService;
import com.flowforge.redis.WorkflowCache;
import com.flowforge.repository.*;
import com.flowforge.security.UserPrincipal;
import com.flowforge.service.AccessControlService;
import com.flowforge.service.WorkflowService;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Caching;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class WorkflowServiceImpl implements WorkflowService {

    private final WorkflowRepository workflowRepository;
    private final WorkflowStepRepository stepRepository;
    private final WorkflowExecutionRepository executionRepository;
    private final ExecutionLogRepository logRepository;
    private final UserRepository userRepository;
    private final AccessControlService access;
    private final WorkflowCache workflowCache;
    private final RedisCacheService redis;
    private final WorkflowMapper mapper;

    @Override
    @Transactional
    @CachePut(cacheNames = CacheNames.WORKFLOWS, key = "#result.id")
    public WorkflowResponse create(WorkflowRequest request, UserPrincipal caller) {
        if (request.getTeamId() == null) {
            throw new BadRequestException("teamId is required");
        }
        Team team = access.getTeamOrThrow(request.getTeamId());
        access.requireMember(caller, team.getId());
        Workflow workflow = workflowRepository.save(Workflow.builder()
                .name(request.getName().trim()).description(request.getDescription())
                .status(WorkflowStatus.DRAFT).team(team).createdBy(userRepository.getReferenceById(caller.getId())).build());
        redis.clear(CacheNames.ANALYTICS);
        return mapper.toResponse(workflowRepository.findById(workflow.getId()).orElseThrow());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<WorkflowResponse> list(UserPrincipal caller, Long teamId, WorkflowStatus status, String search, Pageable pageable) {
        if (teamId != null) {
            access.requireMember(caller, teamId);
        }
        List<Long> visibleTeams = access.visibleTeamIds(caller);
        Specification<Workflow> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(teamId != null ? cb.equal(root.get("team").get("id"), teamId) : root.get("team").get("id").in(visibleTeams));
            if (status != null) {
                p.add(cb.equal(root.get("status"), status));
            }
            if (search != null && !search.isBlank()) {
                p.add(cb.like(cb.lower(root.get("name")), "%" + search.trim().toLowerCase() + "%"));
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
        return PageResponse.of(workflowRepository.findAll(spec, pageable), mapper::toResponse);
    }

    @Override
    public WorkflowResponse get(Long id, UserPrincipal caller) {
        WorkflowResponse workflow = workflowCache.getWorkflow(id); // Redis first, SQL Server on a miss
        access.requireMember(caller, workflow.getTeamId());       // authorization is always checked, never cached
        return workflow;
    }

    @Override
    @Transactional
    @CachePut(cacheNames = CacheNames.WORKFLOWS, key = "#id")
    public WorkflowResponse update(Long id, WorkflowRequest request, UserPrincipal caller) {
        Workflow workflow = find(id);
        access.requireMember(caller, workflow.getTeam().getId());
        workflow.setName(request.getName().trim());
        workflow.setDescription(request.getDescription());
        workflowRepository.saveAndFlush(workflow);
        return mapper.toResponse(workflow);
    }

    @Override
    @Transactional
    @Caching(evict = {
            @CacheEvict(cacheNames = CacheNames.WORKFLOWS, key = "#id"),
            @CacheEvict(cacheNames = CacheNames.WORKFLOW_STEPS, key = "#id")})
    public void delete(Long id, UserPrincipal caller) {
        Workflow workflow = find(id);
        Long teamId = workflow.getTeam().getId();
        boolean creator = workflow.getCreatedBy() != null && workflow.getCreatedBy().getId().equals(caller.getId());
        if (!creator && !access.isManager(caller, teamId)) {
            throw new ForbiddenException("Only the creator or a team owner/admin can delete a workflow");
        }
        logRepository.deleteByWorkflowId(id);
        executionRepository.deleteByWorkflowId(id);
        stepRepository.deleteByWorkflowId(id);
        workflowRepository.delete(workflow);
        redis.clear(CacheNames.ANALYTICS);
        log.info("Workflow {} deleted by user {}", id, caller.getId());
    }

    @Override
    @Transactional
    @CachePut(cacheNames = CacheNames.WORKFLOWS, key = "#id")
    public WorkflowResponse updateStatus(Long id, WorkflowStatus status, UserPrincipal caller) {
        Workflow workflow = find(id);
        access.requireMember(caller, workflow.getTeam().getId());
        if (status == WorkflowStatus.ACTIVE) {
            List<WorkflowStep> steps = stepRepository.findByWorkflowIdOrderByStepOrderAscIdAsc(id);
            if (steps.isEmpty()) {
                throw new BadRequestException("Add at least one step before activating the workflow");
            }
            WorkflowStepServiceImpl.validateLayout(steps);
        }
        workflow.setStatus(status);
        workflowRepository.saveAndFlush(workflow);
        redis.clear(CacheNames.ANALYTICS);
        return mapper.toResponse(workflow);
    }

    private Workflow find(Long id) {
        return workflowRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Workflow not found: " + id));
    }
}
