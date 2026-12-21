package com.flowforge.dto.request;

import com.flowforge.enums.TeamRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AddTeamMemberRequest {
    @NotNull
    private Long userId;

    @Schema(description = "ADMIN or MEMBER (defaults to MEMBER). OWNER is reserved for the team creator.", example = "MEMBER")
    private TeamRole role;
}
