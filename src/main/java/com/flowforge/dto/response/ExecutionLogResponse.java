package com.flowforge.dto.response;

import com.flowforge.enums.LogStatus;
import lombok.*;

import java.time.LocalDateTime;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ExecutionLogResponse {
    private Long id;
    private Long executionId;
    private Long stepId;
    private String stepName;
    private int stepOrder;
    private int attempt;
    private LogStatus status;
    private Object inputData;
    private Object outputData;
    private String errorMessage;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
}
