package com.flowforge.dto.response;

import lombok.*;

import java.util.List;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class FailureAnalyticsResponse {

    private long totalFailures;
    private List<StepFailureCount> topFailingSteps;
    private List<WorkflowFailureCount> failuresByWorkflow;
    private PageResponse<ExecutionResponse> recentFailures;

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor
    public static class StepFailureCount {
        private String stepName;
        private long failures;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor
    public static class WorkflowFailureCount {
        private Long workflowId;
        private String workflowName;
        private long failures;
    }
}
