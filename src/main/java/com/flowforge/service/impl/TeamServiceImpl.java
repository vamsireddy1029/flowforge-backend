package com.flowforge.service.impl;

import com.flowforge.dto.request.AddTeamMemberRequest;
import com.flowforge.dto.request.TeamRequest;
import com.flowforge.dto.response.PageResponse;
import com.flowforge.dto.response.TeamMemberResponse;
import com.flowforge.dto.response.TeamResponse;
import com.flowforge.entity.Team;
import com.flowforge.entity.TeamMember;
import com.flowforge.entity.User;
import com.flowforge.enums.TeamRole;
import com.flowforge.exception.BadRequestException;
import com.flowforge.exception.ForbiddenException;
import com.flowforge.exception.ResourceNotFoundException;
import com.flowforge.mapper.TeamMapper;
import com.flowforge.repository.*;
import com.flowforge.security.UserPrincipal;
import com.flowforge.service.AccessControlService;
import com.flowforge.service.TeamService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TeamServiceImpl implements TeamService {

    private final TeamRepository teamRepository;
    private final TeamMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final WorkflowRepository workflowRepository;
    private final AccessControlService access;
    private final TeamMapper mapper;

    @Override
    @Transactional
    public TeamResponse create(TeamRequest request, UserPrincipal caller) {
        User owner = userRepository.getReferenceById(caller.getId());
        Team team = teamRepository.save(Team.builder().name(request.getName().trim())
                .description(request.getDescription()).owner(owner).build());
        memberRepository.save(TeamMember.builder().team(team).user(owner).role(TeamRole.OWNER).build());
        return mapper.toResponse(teamRepository.findById(team.getId()).orElseThrow(), TeamRole.OWNER);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<TeamResponse> list(UserPrincipal caller, Pageable pageable) {
        Page<Team> page = caller.isAdmin() ? teamRepository.findAll(pageable)
                : teamRepository.findByMemberUserId(caller.getId(), pageable);
        Map<Long, TeamRole> roles = memberRepository
                .findByUserIdAndTeamIds(caller.getId(), page.getContent().stream().map(Team::getId).toList())
                .stream().collect(Collectors.toMap(m -> m.getTeam().getId(), TeamMember::getRole));
        return PageResponse.of(page, t -> mapper.toResponse(t, roles.get(t.getId())));
    }

    @Override
    @Transactional(readOnly = true)
    public TeamResponse get(Long id, UserPrincipal caller) {
        Team team = access.getTeamOrThrow(id);
        access.requireMember(caller, id);
        return mapper.toResponse(team, access.teamRole(caller, id).orElse(null));
    }

    @Override
    @Transactional
    public TeamResponse update(Long id, TeamRequest request, UserPrincipal caller) {
        Team team = access.getTeamOrThrow(id);
        access.requireManager(caller, id);
        team.setName(request.getName().trim());
        team.setDescription(request.getDescription());
        return mapper.toResponse(teamRepository.save(team), access.teamRole(caller, id).orElse(null));
    }

    @Override
    @Transactional
    public void delete(Long id, UserPrincipal caller) {
        Team team = access.getTeamOrThrow(id);
        boolean isOwner = team.getOwner().getId().equals(caller.getId());
        if (!isOwner && !caller.isAdmin()) {
            throw new ForbiddenException("Only the team owner can delete the team");
        }
        if (workflowRepository.existsByTeamId(id)) {
            throw new BadRequestException("Team still has workflows. Delete them first");
        }
        memberRepository.deleteByTeamId(id);
        teamRepository.delete(team);
    }

    @Override
    @Transactional
    public TeamMemberResponse addMember(Long teamId, AddTeamMemberRequest request, UserPrincipal caller) {
        Team team = access.getTeamOrThrow(teamId);
        access.requireManager(caller, teamId);
        TeamRole role = request.getRole() == null ? TeamRole.MEMBER : request.getRole();
        if (role == TeamRole.OWNER) {
            throw new BadRequestException("The OWNER role is reserved for the team creator");
        }
        User user = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + request.getUserId()));
        if (memberRepository.existsByTeamIdAndUserId(teamId, user.getId())) {
            throw new BadRequestException("User is already a member of this team");
        }
        TeamMember member = memberRepository.save(TeamMember.builder().team(team).user(user).role(role).build());
        return mapper.toResponse(member);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<TeamMemberResponse> listMembers(Long teamId, UserPrincipal caller, Pageable pageable) {
        access.getTeamOrThrow(teamId);
        access.requireMember(caller, teamId);
        return PageResponse.of(memberRepository.findByTeamId(teamId, pageable), mapper::toResponse);
    }

    @Override
    @Transactional
    public void removeMember(Long teamId, Long userId, UserPrincipal caller) {
        access.getTeamOrThrow(teamId);
        if (!caller.getId().equals(userId)) { // leaving a team yourself is always allowed
            access.requireManager(caller, teamId);
        }
        TeamMember member = memberRepository.findByTeamIdAndUserId(teamId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("User is not a member of this team"));
        if (member.getRole() == TeamRole.OWNER) {
            throw new BadRequestException("The team owner cannot be removed");
        }
        memberRepository.delete(member);
    }
}
