package com.flowforge.dto.response;

import com.flowforge.enums.TeamRole;
import lombok.*;

import java.time.LocalDateTime;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TeamResponse {
    private Long id;
    private String name;
    private String description;
    private Long ownerId;
    private String ownerName;
    /** The calling user's role in this team (null for global admins who are not members). */
    private TeamRole myRole;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
