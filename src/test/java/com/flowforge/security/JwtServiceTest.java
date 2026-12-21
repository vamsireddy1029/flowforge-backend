package com.flowforge.security;

import com.flowforge.config.FlowForgeProperties;
import com.flowforge.enums.Role;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private JwtService service(String secret, long minutes) {
        FlowForgeProperties props = new FlowForgeProperties();
        props.getJwt().setSecret(secret);
        props.getJwt().setAccessTokenExpirationMinutes(minutes);
        return new JwtService(props);
    }

    private final UserPrincipal user = new UserPrincipal(42L, "a@b.c", "A", Role.USER, "x");

    @Test
    void validTokenReturnsUserId() {
        JwtService jwt = service("0123456789012345678901234567890123456789", 5);
        assertThat(jwt.validateAndGetUserId(jwt.generateAccessToken(user))).contains(42L);
    }

    @Test
    void tamperedExpiredOrForeignTokensAreRejected() {
        JwtService jwt = service("0123456789012345678901234567890123456789", 5);
        String token = jwt.generateAccessToken(user);
        assertThat(jwt.validateAndGetUserId(token + "x")).isEmpty();
        assertThat(jwt.validateAndGetUserId("not-a-jwt")).isEmpty();
        assertThat(service("a-completely-different-secret-of-32-chars!!", 5).validateAndGetUserId(token)).isEmpty();
        assertThat(service("0123456789012345678901234567890123456789", -1).validateAndGetUserId(
                service("0123456789012345678901234567890123456789", -1).generateAccessToken(user))).isEmpty();
    }

    @Test
    void shortSecretIsRejected() {
        assertThatThrownBy(() -> service("short", 5)).isInstanceOf(IllegalStateException.class);
    }
}
