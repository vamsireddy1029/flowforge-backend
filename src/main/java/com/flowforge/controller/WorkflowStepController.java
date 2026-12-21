package com.flowforge.controller;

import com.flowforge.dto.request.ReorderStepsRequest;
import com.flowforge.dto.request.WorkflowStepRequest;
import com.flowforge.dto.response.ApiResponse;
import com.flowforge.dto.response.WorkflowStepResponse;
import com.flowforge.security.UserPrincipal;
import com.flowforge.service.WorkflowStepService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/workflows/{workflowId}/steps")
@RequiredArgsConstructor
@Tag(name = "Workflow Steps", description = "Ordered steps: TRIGGER, HTTP_REQUEST, CONDITION, DELAY, ACTION. Configuration formats are in the README.")
@StandardApiResponses
public class WorkflowStepController {

    private final WorkflowStepService stepService;

    @PostMapping
    @Operation(summary = "Add a step", description = "Appends the step (or inserts it at stepOrder). The configuration is validated for the step type.")
    public ResponseEntity<ApiResponse<WorkflowStepResponse>> add(@PathVariable Long workflowId, @Valid @RequestBody WorkflowStepRequest request,
                                                                 @AuthenticationPrincipal UserPrincipal caller) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Step added successfully", stepService.add(workflowId, request, caller)));
    }

    @GetMapping
    @Operation(summary = "List steps (ordered)", description = "Served from Redis when cached.")
    public ApiResponse<List<WorkflowStepResponse>> list(@PathVariable Long workflowId, @AuthenticationPrincipal UserPrincipal caller) {
        return ApiResponse.ok("Steps retrieved successfully", stepService.list(workflowId, caller));
    }

    @PutMapping("/reorder")
    @Operation(summary = "Reorder steps", description = "Send ALL step ids of the workflow in the desired order.")
    public ApiResponse<List<WorkflowStepResponse>> reorder(@PathVariable Long workflowId, @Valid @RequestBody ReorderStepsRequest request,
                                                           @AuthenticationPrincipal UserPrincipal caller) {
        return ApiResponse.ok("Steps reordered successfully", stepService.reorder(workflowId, request, caller));
    }

    @GetMapping("/{stepId}")
    @Operation(summary = "Get a step")
    public ApiResponse<WorkflowStepResponse> get(@PathVariable Long workflowId, @PathVariable Long stepId, @AuthenticationPrincipal UserPrincipal caller) {
        return ApiResponse.ok("Step retrieved successfully", stepService.get(workflowId, stepId, caller));
    }

    @PutMapping("/{stepId}")
    @Operation(summary = "Update a step")
    public ApiResponse<WorkflowStepResponse> update(@PathVariable Long workflowId, @PathVariable Long stepId,
                                                    @Valid @RequestBody WorkflowStepRequest request, @AuthenticationPrincipal UserPrincipal caller) {
        return ApiResponse.ok("Step updated successfully", stepService.update(workflowId, stepId, request, caller));
    }

    @DeleteMapping("/{stepId}")
    @Operation(summary = "Delete a step", description = "Remaining steps are renumbered.")
    public ApiResponse<Void> delete(@PathVariable Long workflowId, @PathVariable Long stepId, @AuthenticationPrincipal UserPrincipal caller) {
        stepService.delete(workflowId, stepId, caller);
        return ApiResponse.ok("Step deleted successfully", null);
    }
}
