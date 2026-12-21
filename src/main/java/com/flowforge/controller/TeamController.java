package com.flowforge.controller;

import com.flowforge.dto.request.AddTeamMemberRequest;
import com.flowforge.dto.request.TeamRequest;
import com.flowforge.dto.response.ApiResponse;
import com.flowforge.dto.response.PageResponse;
import com.flowforge.dto.response.TeamMemberResponse;
import com.flowforge.dto.response.TeamResponse;
import com.flowforge.security.UserPrincipal;
import com.flowforge.service.TeamService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/teams")
@RequiredArgsConstructor
@Tag(name = "Teams", description = "Teams and team members. Workflows belong to a team; only members can see them.")
@StandardApiResponses
public class TeamController {

    private final TeamService teamService;

    @PostMapping
    @Operation(summary = "Create a team", description = "The caller becomes the team OWNER.")
    public ResponseEntity<ApiResponse<TeamResponse>> create(@Valid @RequestBody TeamRequest request,
                                                            @AuthenticationPrincipal UserPrincipal caller) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Team created successfully", teamService.create(request, caller)));
    }

    @GetMapping
    @Operation(summary = "List my teams", description = "Teams the caller belongs to (all teams for ADMIN). Paginated.")
    public ApiResponse<PageResponse<TeamResponse>> list(@AuthenticationPrincipal UserPrincipal caller,
                                                        @ParameterObject @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return ApiResponse.ok("Teams retrieved successfully", teamService.list(caller, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a team")
    public ApiResponse<TeamResponse> get(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal caller) {
        return ApiResponse.ok("Team retrieved successfully", teamService.get(id, caller));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a team", description = "Team OWNER or team ADMIN only.")
    public ApiResponse<TeamResponse> update(@PathVariable Long id, @Valid @RequestBody TeamRequest request,
                                            @AuthenticationPrincipal UserPrincipal caller) {
        return ApiResponse.ok("Team updated successfully", teamService.update(id, request, caller));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a team", description = "Owner only. The team must not have workflows.")
    public ApiResponse<Void> delete(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal caller) {
        teamService.delete(id, caller);
        return ApiResponse.ok("Team deleted successfully", null);
    }

    @PostMapping("/{teamId}/members")
    @Operation(summary = "Add a team member", description = "Team OWNER or team ADMIN only. Role defaults to MEMBER.")
    public ResponseEntity<ApiResponse<TeamMemberResponse>> addMember(@PathVariable Long teamId, @Valid @RequestBody AddTeamMemberRequest request,
                                                                     @AuthenticationPrincipal UserPrincipal caller) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Member added successfully", teamService.addMember(teamId, request, caller)));
    }

    @GetMapping("/{teamId}/members")
    @Operation(summary = "List team members")
    public ApiResponse<PageResponse<TeamMemberResponse>> listMembers(@PathVariable Long teamId, @AuthenticationPrincipal UserPrincipal caller,
                                                                     @ParameterObject @PageableDefault(size = 50, sort = "id") Pageable pageable) {
        return ApiResponse.ok("Members retrieved successfully", teamService.listMembers(teamId, caller, pageable));
    }

    @DeleteMapping("/{teamId}/members/{userId}")
    @Operation(summary = "Remove a team member", description = "Managers can remove anyone except the owner; any member can remove themselves.")
    public ApiResponse<Void> removeMember(@PathVariable Long teamId, @PathVariable Long userId, @AuthenticationPrincipal UserPrincipal caller) {
        teamService.removeMember(teamId, userId, caller);
        return ApiResponse.ok("Member removed successfully", null);
    }
}
