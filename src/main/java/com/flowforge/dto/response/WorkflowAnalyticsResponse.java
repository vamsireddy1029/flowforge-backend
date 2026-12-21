package com.flowforge.dto.response;

import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class WorkflowAnalyticsResponse {
    private Long workflowId;
    private String workflowName;
    private long totalExecutions;
    private long completed;
    private long failed;
    private double successRate;
}
