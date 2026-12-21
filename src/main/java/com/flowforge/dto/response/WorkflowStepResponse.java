package com.flowforge.dto.response;

import com.flowforge.enums.StepType;
import lombok.*;

import java.time.LocalDateTime;
import java.util.Map;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class WorkflowStepResponse {
    private Long id;
    private Long workflowId;
    private String stepName;
    private StepType stepType;
    private int stepOrder;
    private Map<String, Object> configuration;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
