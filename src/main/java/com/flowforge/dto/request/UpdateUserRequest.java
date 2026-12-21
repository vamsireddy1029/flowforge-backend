package com.flowforge.dto.request;

import com.flowforge.enums.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class UpdateUserRequest {
    @NotBlank @Size(max = 100)
    private String name;

    @Size(min = 8, max = 72, message = "Password must be 8-72 characters")
    @Schema(description = "Optional new password")
    private String password;

    @Schema(description = "Only an ADMIN may change roles")
    private Role role;
}
