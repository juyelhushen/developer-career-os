package com.developercareeros.api.careerprofile.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class JwtCurrentUserProviderTests {

    private static final Instant NOW = Instant.parse("2026-03-04T05:06:07Z");

    private final JwtCurrentUserProvider provider = new JwtCurrentUserProvider();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returnsUuidFromAuthenticatedJwtSubject() {
        var userId = UUID.fromString("12345678-1234-1234-1234-123456789012");
        SecurityContextHolder.getContext().setAuthentication(jwtAuthentication(userId.toString()));

        assertThat(provider.getCurrentUserId()).isEqualTo(userId);
    }

    @Test
    void rejectsMissingAuthentication() {
        SecurityContextHolder.clearContext();

        assertThatIllegalStateException()
                .isThrownBy(provider::getCurrentUserId)
                .withMessage("No authenticated user is available");
    }

    @Test
    void rejectsUnauthenticatedJwtAuthentication() {
        var authentication = new JwtAuthenticationToken(jwt("12345678-1234-1234-1234-123456789012"));
        assertThat(authentication.isAuthenticated()).isFalse();
        SecurityContextHolder.getContext().setAuthentication(authentication);

        assertThatIllegalStateException()
                .isThrownBy(provider::getCurrentUserId)
                .withMessage("No authenticated user is available");
    }

    @Test
    void rejectsAuthenticatedNonJwtAuthentication() {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        "user", "credentials", AuthorityUtils.NO_AUTHORITIES
                )
        );

        assertThatIllegalStateException()
                .isThrownBy(provider::getCurrentUserId)
                .withMessage("No authenticated user is available");
    }

    @Test
    void rejectsInvalidUuidSubjectWithoutReturningAnIdentity() {
        SecurityContextHolder.getContext().setAuthentication(jwtAuthentication("not-a-uuid"));

        assertThatIllegalArgumentException().isThrownBy(provider::getCurrentUserId);
    }

    private JwtAuthenticationToken jwtAuthentication(String subject) {
        return new JwtAuthenticationToken(jwt(subject), AuthorityUtils.NO_AUTHORITIES);
    }

    private Jwt jwt(String subject) {
        return Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .subject(subject)
                .issuedAt(NOW)
                .expiresAt(NOW.plusSeconds(60))
                .build();
    }
}
