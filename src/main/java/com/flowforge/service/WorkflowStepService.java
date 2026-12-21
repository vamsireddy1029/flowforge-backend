package com.flowforge.service;

import com.flowforge.dto.request.ReorderStepsRequest;
import com.flowforge.dto.request.WorkflowStepRequest;
import com.flowforge.dto.response.WorkflowStepResponse;
import com.flowforge.security.UserPrincipal;

import java.util.List;

public interface WorkflowStepService {
    WorkflowStepResponse add(Long workflowId, WorkflowStepRequest request, UserPrincipal caller);
    List<WorkflowStepResponse> list(Long workflowId, UserPrincipal caller);
    WorkflowStepResponse get(Long workflowId, Long stepId, UserPrincipal caller);
    WorkflowStepResponse update(Long workflowId, Long stepId, WorkflowStepRequest request, UserPrincipal caller);
    void delete(Long workflowId, Long stepId, UserPrincipal caller);
    List<WorkflowStepResponse> reorder(Long workflowId, ReorderStepsRequest request, UserPrincipal caller);
}
