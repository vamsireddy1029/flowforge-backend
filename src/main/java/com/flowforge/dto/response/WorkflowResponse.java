package com.flowforge.dto.response;

import com.flowforge.enums.WorkflowStatus;
import lombok.*;

import java.time.LocalDateTime;

/** Not a record on purpose: Redis stores it as typed JSON, which needs a non-final class. */
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class WorkflowResponse {
    private Long id;
    private String name;
    private String description;
    private WorkflowStatus status;
    private Long teamId;
    private String teamName;
    private Long createdById;
    private String createdByName;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
