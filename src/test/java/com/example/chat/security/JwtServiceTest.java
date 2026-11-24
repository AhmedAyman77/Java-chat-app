package com.example.chat.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {
    private static final String SECRET = "unit-test-secret-unit-test-secret-1234";

    private final JwtService jwtService = new JwtService(SECRET, 3600);

    @Test
    void tokenResolvesBackToTheSameUser() {
        String token = jwtService.generateToken("user-1");

        assertThat(jwtService.parseUserId(token)).contains("user-1");
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = jwtService.generateToken("user-1");
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThat(jwtService.parseUserId(tampered)).isEmpty();
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService shortLived = new JwtService(SECRET, -30);

        assertThat(jwtService.parseUserId(shortLived.generateToken("user-1"))).isEmpty();
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        JwtService other = new JwtService("another-secret-another-secret-another-1", 3600);

        assertThat(jwtService.parseUserId(other.generateToken("user-1"))).isEmpty();
    }

    @Test
    void garbageIsRejected() {
        assertThat(jwtService.parseUserId("not-a-token")).isEmpty();
    }

    @Test
    void shortSecretFailsFast() {
        assertThatThrownBy(() -> new JwtService("short", 60))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
