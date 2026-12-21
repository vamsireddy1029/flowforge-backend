package com.flowforge.controller;

import com.flowforge.dto.request.UpdateUserRequest;
import com.flowforge.dto.response.ApiResponse;
import com.flowforge.dto.response.PageResponse;
import com.flowforge.dto.response.UserResponse;
import com.flowforge.security.UserPrincipal;
import com.flowforge.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@Tag(name = "Users", description = "User management. Listing is ADMIN only; other calls are for yourself or ADMIN.")
@StandardApiResponses
public class UserController {

    private final UserService userService;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List users (ADMIN)", description = "Paginated. Example: ?page=0&size=20&sort=name,asc")
    public ApiResponse<PageResponse<UserResponse>> list(@ParameterObject @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return ApiResponse.ok("Users retrieved successfully", userService.list(pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a user")
    public ApiResponse<UserResponse> get(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal caller) {
        return ApiResponse.ok("User retrieved successfully", userService.get(id, caller));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a user", description = "Changes name, optionally password. Only an ADMIN can change the role.")
    public ApiResponse<UserResponse> update(@PathVariable Long id, @Valid @RequestBody UpdateUserRequest request,
                                            @AuthenticationPrincipal UserPrincipal caller) {
        return ApiResponse.ok("User updated successfully", userService.update(id, request, caller));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a user", description = "Fails if the user still owns teams.")
    public ApiResponse<Void> delete(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal caller) {
        userService.delete(id, caller);
        return ApiResponse.ok("User deleted successfully", null);
    }
}
