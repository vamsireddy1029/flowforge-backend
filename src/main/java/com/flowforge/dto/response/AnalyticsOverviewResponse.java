package com.flowforge.dto.response;

import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AnalyticsOverviewResponse {
    private long totalTeams;
    private long totalWorkflows;
    private long activeWorkflows;
    private long totalExecutions;
    private long pendingExecutions;
    private long runningExecutions;
    private long completedExecutions;
    private long failedExecutions;
    /** completed / (completed + failed) * 100, 0 when nothing has finished yet. */
    private double successRate;
    /** Average duration of the most recent 1000 finished executions. */
    private double averageDurationMs;
}
