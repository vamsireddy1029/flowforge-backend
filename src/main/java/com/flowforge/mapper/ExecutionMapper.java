package com.flowforge.mapper;

import com.flowforge.dto.response.ExecutionLogResponse;
import com.flowforge.dto.response.ExecutionResponse;
import com.flowforge.entity.ExecutionLog;
import com.flowforge.entity.WorkflowExecution;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@RequiredArgsConstructor
public class ExecutionMapper {

    private final JsonHelper json;

    public ExecutionResponse toResponse(WorkflowExecution e) {
        Long duration = e.getStartedAt() != null && e.getCompletedAt() != null
                ? Duration.between(e.getStartedAt(), e.getCompletedAt()).toMillis() : null;
        return ExecutionResponse.builder().id(e.getId()).workflowId(e.getWorkflow().getId())
                .workflowName(e.getWorkflow().getName())
                .triggeredById(e.getTriggeredBy() == null ? null : e.getTriggeredBy().getId())
                .triggeredByName(e.getTriggeredBy() == null ? null : e.getTriggeredBy().getName())
                .status(e.getStatus()).startedAt(e.getStartedAt()).completedAt(e.getCompletedAt()).durationMs(duration)
                .errorMessage(e.getErrorMessage()).retryCount(e.getRetryCount()).createdAt(e.getCreatedAt()).build();
    }

    public ExecutionLogResponse toResponse(ExecutionLog l) {
        return ExecutionLogResponse.builder().id(l.getId()).executionId(l.getExecution().getId()).stepId(l.getStepId())
                .stepName(l.getStepName()).stepOrder(l.getStepOrder()).attempt(l.getAttempt()).status(l.getStatus())
                .inputData(json.toObject(l.getInputData())).outputData(json.toObject(l.getOutputData()))
                .errorMessage(l.getErrorMessage()).startedAt(l.getStartedAt()).completedAt(l.getCompletedAt()).build();
    }
}
