package com.flowforge.service;

import com.flowforge.entity.Team;
import com.flowforge.entity.TeamMember;
import com.flowforge.enums.TeamRole;
import com.flowforge.exception.ForbiddenException;
import com.flowforge.exception.ResourceNotFoundException;
import com.flowforge.repository.TeamMemberRepository;
import com.flowforge.repository.TeamRepository;
import com.flowforge.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Central place for resource-level authorization. Global ADMINs can access everything,
 * everybody else only what belongs to the teams they are a member of.
 */
@Service
@RequiredArgsConstructor
public class AccessControlService {

    private final TeamMemberRepository teamMemberRepository;
    private final TeamRepository teamRepository;

    @Transactional(readOnly = true)
    public Optional<TeamRole> teamRole(UserPrincipal user, Long teamId) {
        return teamMemberRepository.findByTeamIdAndUserId(teamId, user.getId()).map(TeamMember::getRole);
    }

    /** Any member (or global admin) may read the team's resources. */
    public void requireMember(UserPrincipal user, Long teamId) {
        if (user.isAdmin()) {
            return;
        }
        if (teamRole(user, teamId).isEmpty()) {
            throw new ForbiddenException("You are not a member of this team");
        }
    }

    /** Team OWNER or ADMIN (or global admin). */
    public void requireManager(UserPrincipal user, Long teamId) {
        if (!isManager(user, teamId)) {
            throw new ForbiddenException("Only team owners or team admins can do this");
        }
    }

    public boolean isManager(UserPrincipal user, Long teamId) {
        if (user.isAdmin()) {
            return true;
        }
        return teamRole(user, teamId).map(r -> r == TeamRole.OWNER || r == TeamRole.ADMIN).orElse(false);
    }

    /** Team ids whose data the user may see. Never empty (contains -1 when none) so it is safe in IN clauses. */
    @Transactional(readOnly = true)
    public List<Long> visibleTeamIds(UserPrincipal user) {
        List<Long> ids = user.isAdmin() ? teamRepository.findAllIds() : teamMemberRepository.findTeamIdsByUserId(user.getId());
        return ids.isEmpty() ? List.of(-1L) : ids;
    }

    public Team getTeamOrThrow(Long teamId) {
        return teamRepository.findById(teamId).orElseThrow(() -> new ResourceNotFoundException("Team not found: " + teamId));
    }
}
