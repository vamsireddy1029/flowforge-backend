package com.flowforge.service.impl;

import com.flowforge.config.FlowForgeProperties;
import com.flowforge.dto.request.LoginRequest;
import com.flowforge.dto.request.RefreshTokenRequest;
import com.flowforge.dto.request.RegisterRequest;
import com.flowforge.dto.response.AuthResponse;
import com.flowforge.dto.response.UserResponse;
import com.flowforge.entity.RefreshToken;
import com.flowforge.entity.User;
import com.flowforge.enums.Role;
import com.flowforge.exception.BadRequestException;
import com.flowforge.exception.UnauthorizedException;
import com.flowforge.mapper.UserMapper;
import com.flowforge.repository.RefreshTokenRepository;
import com.flowforge.repository.UserRepository;
import com.flowforge.security.JwtService;
import com.flowforge.security.UserPrincipal;
import com.flowforge.service.AuthService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UserMapper userMapper;
    private final FlowForgeProperties props;

    @Override
    @Transactional
    public UserResponse register(RegisterRequest request) {
        String email = request.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new BadRequestException("Email is already registered");
        }
        User user = userRepository.save(User.builder()
                .name(request.getName().trim())
                .email(email)
                .password(passwordEncoder.encode(request.getPassword()))
                .role(Role.USER) // self-registration can never create an admin
                .build());
        log.info("User registered: id={}", user.getId());
        return userMapper.toResponse(user);
    }

    @Override
    @Transactional
    public AuthResponse login(LoginRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getEmail().trim(), request.getPassword()));
        User user = userRepository.findByEmailIgnoreCase(request.getEmail().trim())
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));
        return issueTokens(user);
    }

    @Override
    @Transactional
    public AuthResponse refresh(RefreshTokenRequest request) {
        RefreshToken stored = refreshTokenRepository.findByTokenHash(hash(request.getRefreshToken()))
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));
        if (stored.isRevoked() || stored.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new UnauthorizedException("Refresh token expired or revoked");
        }
        stored.setRevoked(true); // rotation: every refresh token can be used once
        return issueTokens(stored.getUser());
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse me(UserPrincipal principal) {
        return userRepository.findById(principal.getId()).map(userMapper::toResponse)
                .orElseThrow(() -> new UnauthorizedException("User no longer exists"));
    }

    private AuthResponse issueTokens(User user) {
        String access = jwtService.generateAccessToken(UserPrincipal.from(user));
        byte[] raw = new byte[48];
        RANDOM.nextBytes(raw);
        String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        refreshTokenRepository.save(RefreshToken.builder()
                .tokenHash(hash(refresh)).user(user)
                .expiresAt(LocalDateTime.now().plusDays(props.getJwt().getRefreshTokenExpirationDays()))
                .revoked(false).build());
        return AuthResponse.builder().accessToken(access).refreshToken(refresh)
                .expiresIn(jwtService.accessTokenTtlSeconds()).user(userMapper.toResponse(user)).build();
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
