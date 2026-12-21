package com.flowforge.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class WorkflowRequest {
    @NotBlank @Size(max = 150)
    @Schema(example = "Welcome email flow")
    private String name;

    @Size(max = 1000)
    private String description;

    @Schema(description = "Team that owns the workflow (required on create, ignored on update)")
    private Long teamId;
}
