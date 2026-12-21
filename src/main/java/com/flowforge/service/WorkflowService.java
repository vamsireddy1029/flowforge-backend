package com.flowforge.service;

import com.flowforge.dto.request.WorkflowRequest;
import com.flowforge.dto.response.PageResponse;
import com.flowforge.dto.response.WorkflowResponse;
import com.flowforge.enums.WorkflowStatus;
import com.flowforge.security.UserPrincipal;
import org.springframework.data.domain.Pageable;

public interface WorkflowService {
    WorkflowResponse create(WorkflowRequest request, UserPrincipal caller);
    PageResponse<WorkflowResponse> list(UserPrincipal caller, Long teamId, WorkflowStatus status, String search, Pageable pageable);
    WorkflowResponse get(Long id, UserPrincipal caller);
    WorkflowResponse update(Long id, WorkflowRequest request, UserPrincipal caller);
    void delete(Long id, UserPrincipal caller);
    WorkflowResponse updateStatus(Long id, WorkflowStatus status, UserPrincipal caller);
}
