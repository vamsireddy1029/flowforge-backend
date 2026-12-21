package com.flowforge.service;

import com.flowforge.dto.request.LoginRequest;
import com.flowforge.dto.request.RefreshTokenRequest;
import com.flowforge.dto.request.RegisterRequest;
import com.flowforge.dto.response.AuthResponse;
import com.flowforge.dto.response.UserResponse;
import com.flowforge.security.UserPrincipal;

public interface AuthService {
    UserResponse register(RegisterRequest request);
    AuthResponse login(LoginRequest request);
    AuthResponse refresh(RefreshTokenRequest request);
    UserResponse me(UserPrincipal principal);
}
