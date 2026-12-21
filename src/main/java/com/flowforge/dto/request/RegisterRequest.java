package com.flowforge.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class RegisterRequest {
    @NotBlank @Size(max = 100)
    @Schema(example = "Jane Doe")
    private String name;

    @NotBlank @Email @Size(max = 255)
    @Schema(example = "jane@example.com")
    private String email;

    @NotBlank @Size(min = 8, max = 72, message = "Password must be 8-72 characters")
    @Schema(example = "Password@123")
    private String password;
}
