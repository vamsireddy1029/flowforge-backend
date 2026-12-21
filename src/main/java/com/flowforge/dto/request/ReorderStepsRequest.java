package com.flowforge.dto.request;

import jakarta.validation.constraints.NotEmpty;
import lombok.*;

import java.util.List;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class ReorderStepsRequest {
    @NotEmpty
    private List<Long> stepIds;
}
