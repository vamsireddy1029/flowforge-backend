package com.flowforge.service;

import com.flowforge.dto.request.AddTeamMemberRequest;
import com.flowforge.dto.request.TeamRequest;
import com.flowforge.dto.response.PageResponse;
import com.flowforge.dto.response.TeamMemberResponse;
import com.flowforge.dto.response.TeamResponse;
import com.flowforge.security.UserPrincipal;
import org.springframework.data.domain.Pageable;

public interface TeamService {
    TeamResponse create(TeamRequest request, UserPrincipal caller);
    PageResponse<TeamResponse> list(UserPrincipal caller, Pageable pageable);
    TeamResponse get(Long id, UserPrincipal caller);
    TeamResponse update(Long id, TeamRequest request, UserPrincipal caller);
    void delete(Long id, UserPrincipal caller);
    TeamMemberResponse addMember(Long teamId, AddTeamMemberRequest request, UserPrincipal caller);
    PageResponse<TeamMemberResponse> listMembers(Long teamId, UserPrincipal caller, Pageable pageable);
    void removeMember(Long teamId, Long userId, UserPrincipal caller);
}
