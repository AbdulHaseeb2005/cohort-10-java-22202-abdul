package com.contactmanager.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    private static final String SECRET = "test-secret-key-for-jwt-unit-tests";

    private final JwtService jwtService = new JwtService(SECRET, 60_000, new ObjectMapper());

    @Test
    void generatesAndValidatesToken() {
        String token = jwtService.generateToken("42");

        assertThat(token.split("\\.")).hasSize(3);
        assertThat(jwtService.extractSubject(token)).isEqualTo("42");
        assertThat(jwtService.isValid(token)).isTrue();
    }

    @Test
    void rejectsTamperedToken() {
        String token = jwtService.generateToken("42");
        char last = token.charAt(token.length() - 1);
        char replacement = last == 'A' ? 'B' : 'A';
        String tampered = token.substring(0, token.length() - 1) + replacement;

        assertThat(jwtService.isValid(tampered)).isFalse();
    }

    @Test
    void rejectsExpiredToken() {
        JwtService shortLived = new JwtService(SECRET, -60_000, new ObjectMapper());
        String token = shortLived.generateToken("42");

        assertThat(shortLived.isValid(token)).isFalse();
    }

    @Test
    void rejectsMalformedToken() {
        assertThat(jwtService.isValid("not-a-jwt")).isFalse();
    }
}
