package com.flowforge.mapper;

import com.flowforge.dto.response.WorkflowResponse;
import com.flowforge.dto.response.WorkflowStepResponse;
import com.flowforge.entity.Workflow;
import com.flowforge.entity.WorkflowStep;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class WorkflowMapper {

    private final JsonHelper json;

    /** Workflow.team and Workflow.createdBy must be loaded (the repositories use entity graphs). */
    public WorkflowResponse toResponse(Workflow w) {
        return WorkflowResponse.builder().id(w.getId()).name(w.getName()).description(w.getDescription())
                .status(w.getStatus()).teamId(w.getTeam().getId()).teamName(w.getTeam().getName())
                .createdById(w.getCreatedBy() == null ? null : w.getCreatedBy().getId())
                .createdByName(w.getCreatedBy() == null ? null : w.getCreatedBy().getName())
                .createdAt(w.getCreatedAt()).updatedAt(w.getUpdatedAt()).build();
    }

    public WorkflowStepResponse toResponse(WorkflowStep s, Long workflowId) {
        return WorkflowStepResponse.builder().id(s.getId()).workflowId(workflowId).stepName(s.getStepName())
                .stepType(s.getStepType()).stepOrder(s.getStepOrder()).configuration(json.toMap(s.getConfiguration()))
                .createdAt(s.getCreatedAt()).updatedAt(s.getUpdatedAt()).build();
    }
}
