package com.flowforge.dto.request;

import com.flowforge.enums.WorkflowStatus;
import jakarta.validation.constraints.NotNull;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class UpdateWorkflowStatusRequest {
    @NotNull
    private WorkflowStatus status;
}
