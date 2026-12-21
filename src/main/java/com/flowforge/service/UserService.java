package com.flowforge.service;

import com.flowforge.dto.request.UpdateUserRequest;
import com.flowforge.dto.response.PageResponse;
import com.flowforge.dto.response.UserResponse;
import com.flowforge.security.UserPrincipal;
import org.springframework.data.domain.Pageable;

public interface UserService {
    PageResponse<UserResponse> list(Pageable pageable);
    UserResponse get(Long id, UserPrincipal caller);
    UserResponse update(Long id, UpdateUserRequest request, UserPrincipal caller);
    void delete(Long id, UserPrincipal caller);
}
