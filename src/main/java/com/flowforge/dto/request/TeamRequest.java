package com.flowforge.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TeamRequest {
    @NotBlank @Size(max = 100)
    @Schema(example = "Marketing Automation")
    private String name;

    @Size(max = 1000)
    @Schema(example = "Team that owns marketing workflows")
    private String description;
}
