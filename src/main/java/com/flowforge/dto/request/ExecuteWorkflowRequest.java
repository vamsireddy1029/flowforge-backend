package com.flowforge.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.util.Map;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class ExecuteWorkflowRequest {
    @Schema(description = "Optional input for the run, available in step configs as {{trigger.<key>}}",
            example = "{\"userId\": 1}")
    private Map<String, Object> payload;
}
