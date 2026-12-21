package com.flowforge.dto.request;

import com.flowforge.enums.StepType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.*;

import java.util.Map;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class WorkflowStepRequest {
    @NotBlank @Size(max = 150)
    @Schema(example = "Fetch user")
    private String stepName;

    @NotNull
    private StepType stepType;

    @Schema(description = "Position (1-based). Omit on create to append at the end.")
    @Min(1)
    private Integer stepOrder;

    @Schema(description = "JSON configuration; the format depends on stepType (see README)",
            example = "{\"method\":\"GET\",\"url\":\"https://jsonplaceholder.typicode.com/todos/1\"}")
    private Map<String, Object> configuration;
}
