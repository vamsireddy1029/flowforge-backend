package com.flowforge.service.impl;

import com.flowforge.dto.request.ReorderStepsRequest;
import com.flowforge.dto.request.WorkflowStepRequest;
import com.flowforge.dto.response.WorkflowStepResponse;
import com.flowforge.engine.StepExecutorRegistry;
import com.flowforge.entity.Workflow;
import com.flowforge.entity.WorkflowStep;
import com.flowforge.enums.StepType;
import com.flowforge.exception.BadRequestException;
import com.flowforge.exception.ResourceNotFoundException;
import com.flowforge.mapper.JsonHelper;
import com.flowforge.mapper.WorkflowMapper;
import com.flowforge.redis.CacheNames;
import com.flowforge.redis.WorkflowCache;
import com.flowforge.repository.WorkflowRepository;
import com.flowforge.repository.WorkflowStepRepository;
import com.flowforge.security.UserPrincipal;
import com.flowforge.service.AccessControlService;
import com.flowforge.service.WorkflowStepService;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** Steps are kept as one ordered list: every mutation re-numbers it 1..n in a single transaction. */
@Service
@RequiredArgsConstructor
public class WorkflowStepServiceImpl implements WorkflowStepService {

    private final WorkflowRepository workflowRepository;
    private final WorkflowStepRepository stepRepository;
    private final StepExecutorRegistry registry;
    private final AccessControlService access;
    private final WorkflowCache workflowCache;
    private final WorkflowMapper mapper;
    private final JsonHelper json;

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.WORKFLOW_STEPS, key = "#workflowId")
    public WorkflowStepResponse add(Long workflowId, WorkflowStepRequest request, UserPrincipal caller) {
        Workflow workflow = loadForWrite(workflowId, caller);
        registry.validate(request.getStepType(), request.getConfiguration());

        List<WorkflowStep> steps = new ArrayList<>(stepRepository.findByWorkflowIdOrderByStepOrderAscIdAsc(workflowId));
        WorkflowStep step = WorkflowStep.builder().workflow(workflow).stepName(request.getStepName().trim())
                .stepType(request.getStepType()).configuration(json.toJson(configOrEmpty(request))).build();
        int index;
        if (request.getStepOrder() != null) {
            index = Math.min(request.getStepOrder() - 1, steps.size());
        } else {
            index = request.getStepType() == StepType.TRIGGER ? 0 : steps.size(); // trigger goes first, others at the end
        }
        steps.add(index, step);
        validateLayout(steps);
        renumberAndSave(steps);
        return mapper.toResponse(step, workflowId);
    }

    @Override
    public List<WorkflowStepResponse> list(Long workflowId, UserPrincipal caller) {
        access.requireMember(caller, workflowCache.getWorkflow(workflowId).getTeamId());
        return new ArrayList<>(workflowCache.getSteps(workflowId)); // cached in Redis
    }

    @Override
    public WorkflowStepResponse get(Long workflowId, Long stepId, UserPrincipal caller) {
        return list(workflowId, caller).stream().filter(s -> s.getId().equals(stepId)).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Step not found: " + stepId));
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.WORKFLOW_STEPS, key = "#workflowId")
    public WorkflowStepResponse update(Long workflowId, Long stepId, WorkflowStepRequest request, UserPrincipal caller) {
        loadForWrite(workflowId, caller);
        registry.validate(request.getStepType(), request.getConfiguration());
        List<WorkflowStep> steps = new ArrayList<>(stepRepository.findByWorkflowIdOrderByStepOrderAscIdAsc(workflowId));
        WorkflowStep step = steps.stream().filter(s -> s.getId().equals(stepId)).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Step not found: " + stepId));
        step.setStepName(request.getStepName().trim());
        step.setStepType(request.getStepType());
        step.setConfiguration(json.toJson(configOrEmpty(request)));
        if (request.getStepOrder() != null && request.getStepOrder() != step.getStepOrder()) {
            steps.remove(step);
            steps.add(Math.min(request.getStepOrder() - 1, steps.size()), step);
        }
        validateLayout(steps);
        renumberAndSave(steps);
        return mapper.toResponse(step, workflowId);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.WORKFLOW_STEPS, key = "#workflowId")
    public void delete(Long workflowId, Long stepId, UserPrincipal caller) {
        loadForWrite(workflowId, caller);
        WorkflowStep step = stepRepository.findByIdAndWorkflowId(stepId, workflowId)
                .orElseThrow(() -> new ResourceNotFoundException("Step not found: " + stepId));
        stepRepository.delete(step);
        List<WorkflowStep> rest = new ArrayList<>(stepRepository.findByWorkflowIdOrderByStepOrderAscIdAsc(workflowId));
        rest.removeIf(s -> s.getId().equals(stepId));
        renumberAndSave(rest);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.WORKFLOW_STEPS, key = "#workflowId")
    public List<WorkflowStepResponse> reorder(Long workflowId, ReorderStepsRequest request, UserPrincipal caller) {
        loadForWrite(workflowId, caller);
        List<WorkflowStep> steps = stepRepository.findByWorkflowIdOrderByStepOrderAscIdAsc(workflowId);
        Map<Long, WorkflowStep> byId = new HashMap<>();
        steps.forEach(s -> byId.put(s.getId(), s));
        List<Long> ids = request.getStepIds();
        if (ids.size() != byId.size() || new HashSet<>(ids).size() != ids.size() || !byId.keySet().containsAll(ids)) {
            throw new BadRequestException("stepIds must list every step of the workflow exactly once");
        }
        List<WorkflowStep> ordered = ids.stream().map(byId::get).toList();
        validateLayout(ordered);
        renumberAndSave(ordered);
        return ordered.stream().map(s -> mapper.toResponse(s, workflowId)).toList();
    }

    /** At most one TRIGGER, and it must be the first step. */
    public static void validateLayout(List<WorkflowStep> steps) {
        long triggers = steps.stream().filter(s -> s.getStepType() == StepType.TRIGGER).count();
        if (triggers > 1) {
            throw new BadRequestException("A workflow can have only one TRIGGER step");
        }
        if (triggers == 1 && steps.get(0).getStepType() != StepType.TRIGGER) {
            throw new BadRequestException("The TRIGGER step must be the first step");
        }
    }

    private void renumberAndSave(List<WorkflowStep> steps) {
        for (int i = 0; i < steps.size(); i++) {
            steps.get(i).setStepOrder(i + 1);
        }
        stepRepository.saveAllAndFlush(steps);
    }

    private Workflow loadForWrite(Long workflowId, UserPrincipal caller) {
        Workflow workflow = workflowRepository.findById(workflowId)
                .orElseThrow(() -> new ResourceNotFoundException("Workflow not found: " + workflowId));
        access.requireMember(caller, workflow.getTeam().getId());
        return workflow;
    }

    private Map<String, Object> configOrEmpty(WorkflowStepRequest request) {
        return request.getConfiguration() == null ? new LinkedHashMap<>() : request.getConfiguration();
    }
}
