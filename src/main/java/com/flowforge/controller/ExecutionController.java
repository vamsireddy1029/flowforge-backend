package com.flowforge.controller;

import com.flowforge.dto.request.ExecuteWorkflowRequest;
import com.flowforge.dto.response.ApiResponse;
import com.flowforge.dto.response.ExecutionLogResponse;
import com.flowforge.dto.response.ExecutionResponse;
import com.flowforge.dto.response.PageResponse;
import com.flowforge.enums.ExecutionStatus;
import com.flowforge.security.UserPrincipal;
import com.flowforge.service.WorkflowExecutionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "Executions", description = "Run workflows asynchronously through Kafka, follow their status and logs, retry failures.")
@StandardApiResponses
public class ExecutionController {

    private final WorkflowExecutionService executionService;

    @PostMapping("/workflows/{workflowId}/execute")
    @Operation(summary = "Execute a workflow",
            description = "Workflow must be ACTIVE. Creates a PENDING execution and returns 202 immediately; a Kafka consumer runs the steps. Poll GET /api/executions/{id}.")
    public ResponseEntity<ApiResponse<ExecutionResponse>> execute(@PathVariable Long workflowId,
                                                                  @RequestBody(required = false) ExecuteWorkflowRequest request,
                                                                  @AuthenticationPrincipal UserPrincipal caller) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok("Workflow execution queued", executionService.execute(workflowId, request, caller)));
    }

    @GetMapping("/executions")
    @Operation(summary = "List executions", description = "Executions of the caller's teams. Optional filters: workflowId, status.")
    public ApiResponse<PageResponse<ExecutionResponse>> list(@AuthenticationPrincipal UserPrincipal caller,
                                                             @RequestParam(required = false) Long workflowId,
                                                             @RequestParam(required = false) ExecutionStatus status,
                                                             @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok("Executions retrieved successfully", executionService.list(caller, workflowId, status, pageable));
    }

    @GetMapping("/executions/{executionId}")
    @Operation(summary = "Get an execution")
    public ApiResponse<ExecutionResponse> get(@PathVariable Long executionId, @AuthenticationPrincipal UserPrincipal caller) {
        return ApiResponse.ok("Execution retrieved successfully", executionService.get(executionId, caller));
    }

    @GetMapping("/workflows/{workflowId}/executions")
    @Operation(summary = "List executions of a workflow")
    public ApiResponse<PageResponse<ExecutionResponse>> listForWorkflow(@PathVariable Long workflowId, @AuthenticationPrincipal UserPrincipal caller,
                                                                        @RequestParam(required = false) ExecutionStatus status,
                                                                        @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok("Executions retrieved successfully", executionService.list(caller, workflowId, status, pageable));
    }

    @PostMapping("/executions/{executionId}/retry")
    @Operation(summary = "Retry a failed execution",
            description = "Only FAILED executions (up to flowforge.execution.max-retries). The execution goes back to PENDING and a new Kafka event is queued.")
    public ResponseEntity<ApiResponse<ExecutionResponse>> retry(@PathVariable Long executionId, @AuthenticationPrincipal UserPrincipal caller) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.ok("Execution retry queued", executionService.retry(executionId, caller)));
    }

    @GetMapping("/executions/{executionId}/logs")
    @Operation(summary = "Step logs of an execution", description = "One entry per step and attempt, with input, output and error message.")
    public ApiResponse<PageResponse<ExecutionLogResponse>> logs(@PathVariable Long executionId, @AuthenticationPrincipal UserPrincipal caller,
                                                                @ParameterObject @PageableDefault(size = 100, sort = "id") Pageable pageable) {
        return ApiResponse.ok("Execution logs retrieved successfully", executionService.logs(executionId, caller, pageable));
    }
}
