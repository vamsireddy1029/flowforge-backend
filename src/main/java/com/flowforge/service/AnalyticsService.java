package com.flowforge.service;

import com.flowforge.dto.response.*;
import com.flowforge.security.UserPrincipal;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface AnalyticsService {
    AnalyticsOverviewResponse overview(UserPrincipal caller);
    List<WorkflowAnalyticsResponse> workflows(UserPrincipal caller);
    List<DailyExecutionStats> executions(UserPrincipal caller, int days);
    FailureAnalyticsResponse failures(UserPrincipal caller, Pageable pageable);
}
