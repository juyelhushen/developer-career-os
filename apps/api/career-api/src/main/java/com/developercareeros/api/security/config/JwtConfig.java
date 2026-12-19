package com.developercareeros.api.security.config;

import com.developercareeros.api.identity.enums.IdentityUserStatus;
import com.developercareeros.api.identity.repository.RefreshTokenRepository;
import com.developercareeros.api.security.jwt.JwtProperties;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class JwtConfig {

    @Bean
    public SecretKey jwtSecretKey(JwtProperties properties) {
        byte[] keyBytes;

        try {
            keyBytes = Base64.getDecoder().decode(properties.secret());
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "JWT_SECRET must be a valid Base64-encoded value",
                    exception
            );
        }

        if (keyBytes.length < 32) {
            throw new IllegalStateException(
                    "JWT secret must contain at least 32 bytes"
            );
        }

        return new SecretKeySpec(keyBytes, "HmacSHA256");
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {
        return new NimbusJwtEncoder(
                new ImmutableSecret<>(jwtSecretKey)
        );
    }

    @Bean
    public JwtDecoder jwtDecoder(
            SecretKey jwtSecretKey,
            JwtProperties properties,
            Clock clock,
            RefreshTokenRepository refreshTokenRepository
    ) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withSecretKey(jwtSecretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

        OAuth2TokenValidator<org.springframework.security.oauth2.jwt.Jwt> subjectValidator = jwt -> {
            String subject = jwt.getSubject();
            try {
                return UUID.fromString(subject).toString().equals(subject)
                        ? OAuth2TokenValidatorResult.success()
                        : invalidSubject();
            } catch (IllegalArgumentException | NullPointerException exception) {
                return invalidSubject();
            }
        };
        OAuth2TokenValidator<org.springframework.security.oauth2.jwt.Jwt> timestampValidator = jwt -> {
            Instant issuedAt = jwt.getIssuedAt();
            Instant expiresAt = jwt.getExpiresAt();
            if (issuedAt == null || expiresAt == null || jwt.getId() == null || jwt.getId().isBlank()
                    || issuedAt.isAfter(clock.instant().plusSeconds(60))
                    || !expiresAt.isAfter(issuedAt)) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "JWT timestamps are invalid.", null)
                );
            }
            return OAuth2TokenValidatorResult.success();
        };
        OAuth2TokenValidator<org.springframework.security.oauth2.jwt.Jwt> sessionValidator = jwt -> {
            String sessionIdClaim = jwt.getClaimAsString("sid");
            try {
                UUID userId = UUID.fromString(jwt.getSubject());
                UUID sessionId = UUID.fromString(sessionIdClaim);
                if (!sessionId.toString().equals(sessionIdClaim)
                        || !refreshTokenRepository
                        .existsByUser_IdAndFamilyIdAndUser_StatusAndRevokedAtIsNullAndExpiresAtAfter(
                        userId,
                        sessionId,
                        IdentityUserStatus.ACTIVE,
                        clock.instant()
                )) {
                    return invalidSession();
                }
                return OAuth2TokenValidatorResult.success();
            } catch (IllegalArgumentException | NullPointerException exception) {
                return invalidSession();
            }
        };
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                org.springframework.security.oauth2.jwt.JwtValidators
                        .createDefaultWithIssuer(properties.issuer()),
                subjectValidator,
                timestampValidator,
                sessionValidator
        ));

        return decoder;
    }

    private static OAuth2TokenValidatorResult invalidSubject() {
        return OAuth2TokenValidatorResult.failure(
                new OAuth2Error("invalid_token", "JWT subject must be a UUID.", null)
        );
    }

    private static OAuth2TokenValidatorResult invalidSession() {
        return OAuth2TokenValidatorResult.failure(
                new OAuth2Error("invalid_token", "JWT session is invalid or inactive.", null)
        );
    }

}
