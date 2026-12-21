package com.flowforge.service.impl;

import com.flowforge.dto.request.UpdateUserRequest;
import com.flowforge.dto.response.PageResponse;
import com.flowforge.dto.response.UserResponse;
import com.flowforge.entity.User;
import com.flowforge.exception.BadRequestException;
import com.flowforge.exception.ForbiddenException;
import com.flowforge.exception.ResourceNotFoundException;
import com.flowforge.mapper.UserMapper;
import com.flowforge.repository.*;
import com.flowforge.security.UserPrincipal;
import com.flowforge.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final WorkflowRepository workflowRepository;
    private final WorkflowExecutionRepository executionRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper userMapper;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<UserResponse> list(Pageable pageable) {
        return PageResponse.of(userRepository.findAll(pageable), userMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse get(Long id, UserPrincipal caller) {
        requireSelfOrAdmin(id, caller);
        return userMapper.toResponse(find(id));
    }

    @Override
    @Transactional
    public UserResponse update(Long id, UpdateUserRequest request, UserPrincipal caller) {
        requireSelfOrAdmin(id, caller);
        User user = find(id);
        user.setName(request.getName().trim());
        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            user.setPassword(passwordEncoder.encode(request.getPassword()));
            refreshTokenRepository.deleteByUserId(id); // force re-login on other devices
        }
        if (request.getRole() != null && request.getRole() != user.getRole()) {
            if (!caller.isAdmin()) {
                throw new ForbiddenException("Only an ADMIN can change roles");
            }
            user.setRole(request.getRole());
        }
        return userMapper.toResponse(userRepository.save(user));
    }

    @Override
    @Transactional
    public void delete(Long id, UserPrincipal caller) {
        requireSelfOrAdmin(id, caller);
        User user = find(id);
        if (teamRepository.existsByOwnerId(id)) {
            throw new BadRequestException("User owns teams. Delete those teams first");
        }
        teamMemberRepository.deleteByUserId(id);
        refreshTokenRepository.deleteByUserId(id);
        workflowRepository.clearCreatedBy(id);
        executionRepository.clearTriggeredBy(id);
        userRepository.delete(user);
    }

    private User find(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("User not found: " + id));
    }

    private void requireSelfOrAdmin(Long id, UserPrincipal caller) {
        if (!caller.isAdmin() && !caller.getId().equals(id)) {
            throw new ForbiddenException("You can only access your own account");
        }
    }
}
