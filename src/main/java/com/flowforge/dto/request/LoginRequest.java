package com.flowforge.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class LoginRequest {
    @NotBlank @Email
    @Schema(example = "jane@example.com")
    private String email;

    @NotBlank
    @Schema(example = "Password@123")
    private String password;
}
