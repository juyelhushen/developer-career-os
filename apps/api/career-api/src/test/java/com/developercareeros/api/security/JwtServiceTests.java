package com.developercareeros.api.security;

import com.developercareeros.api.security.jwt.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class JwtServiceTests {

    @Autowired
    private JwtService jwtService;

    @Test
    void shouldGenerateAndValidateAccessToken() {
        UUID userId = UUID.randomUUID();

        String token = jwtService.generateAccessToken(userId);

        assertNotNull(token);

        Jwt jwt = jwtService.validateToken(token);

        assertEquals(userId.toString(), jwt.getSubject());
        assertEquals("nextrole-api", jwt.getIssuer().toString());
        assertNotNull(jwt.getIssuedAt());
        assertNotNull(jwt.getExpiresAt());
        assertNotNull(jwt.getId());
    }

    @Test
    void shouldRejectTokenWithInvalidSignature() {
        String token = jwtService.generateAccessToken(UUID.randomUUID());

        String tamperedToken = token.substring(0, token.length() - 2) + "xx";

        assertThrows(
                JwtException.class,
                () -> jwtService.validateToken(tamperedToken)
        );
    }
}