package com.flowforge.controller;

import com.flowforge.dto.request.UpdateWorkflowStatusRequest;
import com.flowforge.dto.request.WorkflowRequest;
import com.flowforge.dto.response.ApiResponse;
import com.flowforge.dto.response.PageResponse;
import com.flowforge.dto.response.WorkflowResponse;
import com.flowforge.enums.WorkflowStatus;
import com.flowforge.security.UserPrincipal;
import com.flowforge.service.WorkflowService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/workflows")
@RequiredArgsConstructor
@Tag(name = "Workflows", description = "Create and manage workflows. Reads are served from Redis when cached.")
@StandardApiResponses
public class WorkflowController {

    private final WorkflowService workflowService;

    @PostMapping
    @Operation(summary = "Create a workflow", description = "Created as DRAFT inside the given team (caller must be a member).")
    public ResponseEntity<ApiResponse<WorkflowResponse>> create(@Valid @RequestBody WorkflowRequest request,
                                                                @AuthenticationPrincipal UserPrincipal caller) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Workflow created successfully", workflowService.create(request, caller)));
    }

    @GetMapping
    @Operation(summary = "List workflows", description = "Workflows of the caller's teams. Filters: teamId, status, search (name). Paginated and sortable.")
    public ApiResponse<PageResponse<WorkflowResponse>> list(@AuthenticationPrincipal UserPrincipal caller,
                                                            @RequestParam(required = false) Long teamId,
                                                            @RequestParam(required = false) WorkflowStatus status,
                                                            @RequestParam(required = false) String search,
                                                            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = org.springframework.data.domain.Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok("Workflows retrieved successfully", workflowService.list(caller, teamId, status, search, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a workflow")
    public ApiResponse<WorkflowResponse> get(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal caller) {
        return ApiResponse.ok("Workflow retrieved successfully", workflowService.get(id, caller));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a workflow", description = "Updates name and description.")
    public ApiResponse<WorkflowResponse> update(@PathVariable Long id, @Valid @RequestBody WorkflowRequest request,
                                                @AuthenticationPrincipal UserPrincipal caller) {
        return ApiResponse.ok("Workflow updated successfully", workflowService.update(id, request, caller));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a workflow", description = "Also deletes its steps, executions and logs. Creator or team owner/admin only.")
    public ApiResponse<Void> delete(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal caller) {
        workflowService.delete(id, caller);
        return ApiResponse.ok("Workflow deleted successfully", null);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Change workflow status", description = "DRAFT, ACTIVE or INACTIVE. A workflow needs at least one step (and a valid layout) to become ACTIVE.")
    public ApiResponse<WorkflowResponse> updateStatus(@PathVariable Long id, @Valid @RequestBody UpdateWorkflowStatusRequest request,
                                                      @AuthenticationPrincipal UserPrincipal caller) {
        return ApiResponse.ok("Workflow status updated successfully", workflowService.updateStatus(id, request.getStatus(), caller));
    }
}
