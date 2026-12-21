package com.flowforge.service;

import com.flowforge.config.FlowForgeProperties;
import com.flowforge.dto.request.LoginRequest;
import com.flowforge.dto.request.RefreshTokenRequest;
import com.flowforge.dto.request.RegisterRequest;
import com.flowforge.dto.response.AuthResponse;
import com.flowforge.entity.RefreshToken;
import com.flowforge.entity.User;
import com.flowforge.enums.Role;
import com.flowforge.exception.BadRequestException;
import com.flowforge.exception.UnauthorizedException;
import com.flowforge.mapper.UserMapper;
import com.flowforge.repository.RefreshTokenRepository;
import com.flowforge.repository.UserRepository;
import com.flowforge.security.JwtService;
import com.flowforge.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock UserRepository userRepository;
    @Mock RefreshTokenRepository refreshTokenRepository;
    @Mock AuthenticationManager authenticationManager;

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private AuthServiceImpl service;

    @BeforeEach
    void setUp() {
        FlowForgeProperties props = new FlowForgeProperties();
        props.getJwt().setSecret("0123456789012345678901234567890123456789");
        service = new AuthServiceImpl(userRepository, refreshTokenRepository, encoder, authenticationManager,
                new JwtService(props), new UserMapper(), props);
    }

    @Test
    void registerHashesPasswordAndAlwaysCreatesUserRole() {
        when(userRepository.existsByEmailIgnoreCase("jane@x.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(i -> { User u = i.getArgument(0); u.setId(1L); return u; });

        var response = service.register(new RegisterRequest("Jane", "Jane@X.com", "Password@1"));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getPassword()).isNotEqualTo("Password@1");
        assertThat(encoder.matches("Password@1", saved.getValue().getPassword())).isTrue();
        assertThat(saved.getValue().getRole()).isEqualTo(Role.USER);
        assertThat(response.getEmail()).isEqualTo("jane@x.com");
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(userRepository.existsByEmailIgnoreCase("jane@x.com")).thenReturn(true);
        assertThatThrownBy(() -> service.register(new RegisterRequest("Jane", "jane@x.com", "Password@1")))
                .isInstanceOf(BadRequestException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void loginWithBadCredentialsFails() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));
        assertThatThrownBy(() -> service.login(new LoginRequest("jane@x.com", "wrong"))).isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void loginIssuesAccessAndRefreshTokenAndStoresOnlyTheHash() {
        User user = User.builder().id(1L).name("Jane").email("jane@x.com").password("h").role(Role.USER).build();
        when(userRepository.findByEmailIgnoreCase("jane@x.com")).thenReturn(Optional.of(user));

        AuthResponse r = service.login(new LoginRequest("jane@x.com", "Password@1"));

        ArgumentCaptor<RefreshToken> stored = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(stored.capture());
        assertThat(r.getAccessToken()).isNotBlank();
        assertThat(stored.getValue().getTokenHash()).hasSize(64).isNotEqualTo(r.getRefreshToken());
    }

    @Test
    void refreshRotatesTokenAndRejectsReuse() {
        User user = User.builder().id(1L).name("Jane").email("jane@x.com").password("h").role(Role.USER).build();
        RefreshToken token = RefreshToken.builder().user(user).revoked(false).expiresAt(LocalDateTime.now().plusDays(1)).build();
        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.of(token));

        AuthResponse r = service.refresh(new RefreshTokenRequest("raw"));

        assertThat(token.isRevoked()).isTrue();
        assertThat(r.getRefreshToken()).isNotEqualTo("raw");
        assertThatThrownBy(() -> service.refresh(new RefreshTokenRequest("raw"))).isInstanceOf(UnauthorizedException.class);
    }
}
