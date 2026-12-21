package com.flowforge.dto.response;

import com.flowforge.enums.ExecutionStatus;
import lombok.*;

import java.time.LocalDateTime;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ExecutionResponse {
    private Long id;
    private Long workflowId;
    private String workflowName;
    private Long triggeredById;
    private String triggeredByName;
    private ExecutionStatus status;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
    /** Wall-clock duration in milliseconds, once the execution has finished. */
    private Long durationMs;
    private String errorMessage;
    private int retryCount;
    private LocalDateTime createdAt;
}
