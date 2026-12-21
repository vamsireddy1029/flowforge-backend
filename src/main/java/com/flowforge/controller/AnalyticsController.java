package com.flowforge.controller;

import com.flowforge.dto.response.*;
import com.flowforge.security.UserPrincipal;
import com.flowforge.service.AnalyticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
@Tag(name = "Analytics", description = "Aggregated statistics for the caller's teams (all teams for ADMIN). Cached in Redis for 60 seconds.")
@StandardApiResponses
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @GetMapping("/overview")
    @Operation(summary = "Overview", description = "Totals, status counts, success rate and average duration.")
    public ApiResponse<AnalyticsOverviewResponse> overview(@AuthenticationPrincipal UserPrincipal caller) {
        return ApiResponse.ok("Analytics overview retrieved successfully", analyticsService.overview(caller));
    }

    @GetMapping("/workflows")
    @Operation(summary = "Per-workflow statistics")
    public ApiResponse<List<WorkflowAnalyticsResponse>> workflows(@AuthenticationPrincipal UserPrincipal caller) {
        return ApiResponse.ok("Workflow analytics retrieved successfully", analyticsService.workflows(caller));
    }

    @GetMapping("/executions")
    @Operation(summary = "Executions per day", description = "Zero-filled daily series for the last N days (default 7, max 90).")
    public ApiResponse<List<DailyExecutionStats>> executions(@AuthenticationPrincipal UserPrincipal caller,
                                                             @RequestParam(defaultValue = "7") int days) {
        return ApiResponse.ok("Execution analytics retrieved successfully", analyticsService.executions(caller, days));
    }

    @GetMapping("/failures")
    @Operation(summary = "Failure analytics", description = "Failure totals, top failing steps/workflows and a page of the most recent failed executions.")
    public ApiResponse<FailureAnalyticsResponse> failures(@AuthenticationPrincipal UserPrincipal caller,
                                                          @ParameterObject @PageableDefault(size = 10) Pageable pageable) {
        return ApiResponse.ok("Failure analytics retrieved successfully", analyticsService.failures(caller, pageable));
    }
}
