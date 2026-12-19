package com.developercareeros.api.security;

import com.developercareeros.api.identity.IdentityTestConfiguration;
import com.developercareeros.api.identity.entity.IdentityUser;
import com.developercareeros.api.identity.entity.RefreshToken;
import com.developercareeros.api.identity.repository.IdentityUserRepository;
import com.developercareeros.api.identity.repository.RefreshTokenRepository;
import com.developercareeros.api.security.jwt.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;

import java.util.UUID;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(IdentityTestConfiguration.class)
class JwtServiceTests {

    @Autowired
    private JwtService jwtService;

    @Autowired
    private IdentityUserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Test
    void shouldGenerateAndValidateAccessToken() {
        TestSession session = createActiveSession();

        String token = jwtService.generateAccessToken(session.userId(), session.sessionId());

        assertNotNull(token);

        Jwt jwt = jwtService.validateToken(token);

        assertEquals(session.userId().toString(), jwt.getSubject());
        assertEquals(session.sessionId().toString(), jwt.getClaimAsString("sid"));
        assertEquals("https://nextrole-api", jwt.getIssuer().toString());
        assertNotNull(jwt.getIssuedAt());
        assertNotNull(jwt.getExpiresAt());
        assertNotNull(jwt.getId());
    }

    @Test
    void shouldRejectTokenWithInvalidSignature() {
        TestSession session = createActiveSession();
        String token = jwtService.generateAccessToken(session.userId(), session.sessionId());

        String tamperedToken = token.substring(0, token.length() - 2) + "xx";

        assertThrows(
                JwtException.class,
                () -> jwtService.validateToken(tamperedToken)
        );
    }

    private TestSession createActiveSession() {
        Instant now = Instant.now();
        IdentityUser user = new IdentityUser("jwt-" + UUID.randomUUID() + "@example.test");
        user.activate(now);
        user = userRepository.saveAndFlush(user);

        UUID sessionId = UUID.randomUUID();
        refreshTokenRepository.saveAndFlush(new RefreshToken(
                user,
                "jwt-service-test-" + UUID.randomUUID(),
                sessionId,
                now.plusSeconds(3600)
        ));
        return new TestSession(user.getId(), sessionId);
    }

    private record TestSession(UUID userId, UUID sessionId) {
    }
}