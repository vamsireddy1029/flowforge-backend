package com.flowforge.dto.response;

import com.flowforge.enums.TeamRole;
import lombok.*;

import java.time.LocalDateTime;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TeamMemberResponse {
    private Long id;
    private Long userId;
    private String name;
    private String email;
    private TeamRole role;
    private LocalDateTime joinedAt;
}
