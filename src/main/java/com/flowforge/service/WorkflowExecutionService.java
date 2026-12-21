package com.flowforge.service;

import com.flowforge.dto.request.ExecuteWorkflowRequest;
import com.flowforge.dto.response.ExecutionLogResponse;
import com.flowforge.dto.response.ExecutionResponse;
import com.flowforge.dto.response.PageResponse;
import com.flowforge.enums.ExecutionStatus;
import com.flowforge.security.UserPrincipal;
import org.springframework.data.domain.Pageable;

public interface WorkflowExecutionService {
    ExecutionResponse execute(Long workflowId, ExecuteWorkflowRequest request, UserPrincipal caller);
    PageResponse<ExecutionResponse> list(UserPrincipal caller, Long workflowId, ExecutionStatus status, Pageable pageable);
    ExecutionResponse get(Long executionId, UserPrincipal caller);
    ExecutionResponse retry(Long executionId, UserPrincipal caller);
    PageResponse<ExecutionLogResponse> logs(Long executionId, UserPrincipal caller, Pageable pageable);
}
