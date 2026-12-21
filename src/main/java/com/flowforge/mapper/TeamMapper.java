package com.flowforge.mapper;

import com.flowforge.dto.response.TeamMemberResponse;
import com.flowforge.dto.response.TeamResponse;
import com.flowforge.entity.Team;
import com.flowforge.entity.TeamMember;
import com.flowforge.enums.TeamRole;
import org.springframework.stereotype.Component;

@Component
public class TeamMapper {

    public TeamResponse toResponse(Team t, TeamRole myRole) {
        return TeamResponse.builder().id(t.getId()).name(t.getName()).description(t.getDescription())
                .ownerId(t.getOwner().getId()).ownerName(t.getOwner().getName()).myRole(myRole)
                .createdAt(t.getCreatedAt()).updatedAt(t.getUpdatedAt()).build();
    }

    public TeamMemberResponse toResponse(TeamMember m) {
        return TeamMemberResponse.builder().id(m.getId()).userId(m.getUser().getId()).name(m.getUser().getName())
                .email(m.getUser().getEmail()).role(m.getRole()).joinedAt(m.getJoinedAt()).build();
    }
}
