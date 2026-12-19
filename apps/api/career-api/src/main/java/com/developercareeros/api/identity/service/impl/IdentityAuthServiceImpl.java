package com.developercareeros.api.identity.service.impl;

import com.developercareeros.api.common.exception.ResourceNotFoundException;
import com.developercareeros.api.identity.IdentityEmailNormalizer;
import com.developercareeros.api.identity.IdentityPasswordPolicy;
import com.developercareeros.api.identity.config.IdentityProperties;
import com.developercareeros.api.identity.dto.response.LoginResponse;
import com.developercareeros.api.identity.entity.EmailVerificationToken;
import com.developercareeros.api.identity.entity.IdentityUser;
import com.developercareeros.api.identity.entity.PasswordResetToken;
import com.developercareeros.api.identity.entity.RefreshToken;
import com.developercareeros.api.identity.enums.IdentityUserStatus;
import com.developercareeros.api.identity.exception.InvalidCredentialsException;
import com.developercareeros.api.identity.exception.InvalidIdentityTokenException;
import com.developercareeros.api.identity.exception.RateLimitExceededException;
import com.developercareeros.api.identity.exception.RefreshTokenReuseException;
import com.developercareeros.api.identity.repository.EmailVerificationTokenRepository;
import com.developercareeros.api.identity.repository.IdentityUserRepository;
import com.developercareeros.api.identity.repository.PasswordResetTokenRepository;
import com.developercareeros.api.identity.repository.RefreshTokenRepository;
import com.developercareeros.api.identity.repository.UserCredentialRepository;
import com.developercareeros.api.identity.service.AfterCommitExecutor;
import com.developercareeros.api.identity.service.EmailVerificationSender;
import com.developercareeros.api.identity.service.IdentityAuthService;
import com.developercareeros.api.identity.service.IssuedSession;
import com.developercareeros.api.identity.service.PasswordResetSender;
import com.developercareeros.api.identity.service.RequestThrottle;
import com.developercareeros.api.security.jwt.JwtProperties;
import com.developercareeros.api.security.jwt.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.security.SecureRandom;
import java.util.Base64;

@Service
public class IdentityAuthServiceImpl implements IdentityAuthService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final IdentityUserRepository userRepository;
    private final UserCredentialRepository credentialRepository;
    private final EmailVerificationTokenRepository verificationTokenRepository;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;
    private final IdentityProperties identityProperties;
    private final VerificationTokenGenerator tokenGenerator;
    private final EmailVerificationSender verificationSender;
    private final PasswordResetSender passwordResetSender;
    private final RequestThrottle requestThrottle;
    private final AfterCommitExecutor afterCommitExecutor;
    private final Clock clock;
    private final String dummyPasswordHash;

    public IdentityAuthServiceImpl(
            IdentityUserRepository userRepository,
            UserCredentialRepository credentialRepository,
            EmailVerificationTokenRepository verificationTokenRepository,
            PasswordResetTokenRepository resetTokenRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            JwtProperties jwtProperties,
            IdentityProperties identityProperties,
            VerificationTokenGenerator tokenGenerator,
            EmailVerificationSender verificationSender,
            PasswordResetSender passwordResetSender,
            RequestThrottle requestThrottle,
            AfterCommitExecutor afterCommitExecutor,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.credentialRepository = credentialRepository;
        this.verificationTokenRepository = verificationTokenRepository;
        this.resetTokenRepository = resetTokenRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.jwtProperties = jwtProperties;
        this.identityProperties = identityProperties;
        this.tokenGenerator = tokenGenerator;
        this.verificationSender = verificationSender;
        this.passwordResetSender = passwordResetSender;
        this.requestThrottle = requestThrottle;
        this.afterCommitExecutor = afterCommitExecutor;
        this.clock = clock;
        this.dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Override
    @Transactional
    public void verifyEmail(String rawToken) {
        String hash = tokenGenerator.hashToken(rawToken);
        UUID userId = verificationTokenRepository.findUserIdByTokenHash(hash)
                .orElseThrow(InvalidIdentityTokenException::new);
        IdentityUser user = lockUser(userId);
        EmailVerificationToken token = verificationTokenRepository.findByTokenHashForUpdate(hash)
                .orElseThrow(InvalidIdentityTokenException::new);

        if (!token.getUser().getId().equals(user.getId())
                || !token.isUsable(clock.instant())
                || user.getStatus() != IdentityUserStatus.PENDING_VERIFICATION) {
            throw new InvalidIdentityTokenException();
        }

        Instant now = clock.instant();
        user.activate(now);
        token.consume(now);
    }

    @Override
    @Transactional
    public void resendVerification(String email, String throttleKey) {
        if (!requestThrottle.allow("resend:" + throttleKey)) {
            throw new RateLimitExceededException();
        }
        String normalizedEmail = IdentityEmailNormalizer.normalize(email);
        userRepository.findByNormalizedEmailForUpdate(normalizedEmail)
                .filter(user -> user.getStatus() == IdentityUserStatus.PENDING_VERIFICATION)
                .ifPresent(user -> {
                    Instant now = clock.instant();
                    invalidateVerificationTokens(user.getId(), now);
                    String rawToken = tokenGenerator.generateToken();
                    verificationTokenRepository.save(new EmailVerificationToken(
                            user,
                            tokenGenerator.hashToken(rawToken),
                            now.plus(identityProperties.emailVerificationTtl())
                    ));
                    afterCommitExecutor.execute(() ->
                            verificationSender.sendVerificationEmail(user.getEmail(), rawToken));
                });
    }

    @Override
    @Transactional(noRollbackFor = InvalidCredentialsException.class)
    public IssuedSession login(String email, String password) {
        String normalizedEmail = IdentityEmailNormalizer.normalize(email);
        IdentityUser user = userRepository.findByNormalizedEmailForUpdate(normalizedEmail)
                .orElse(null);

        if (user == null) {
            passwordEncoder.matches(password, dummyPasswordHash);
            throw new InvalidCredentialsException();
        }

        var credential = credentialRepository.findByUserIdForUpdate(user.getId())
                .orElseThrow(InvalidCredentialsException::new);
        Instant now = clock.instant();
        boolean matches = matchesPassword(password, credential.getPasswordHash());

        if (user.getStatus() != IdentityUserStatus.ACTIVE) {
            throw new InvalidCredentialsException();
        }
        if (credential.getLockedUntil() != null) {
            if (credential.getLockedUntil().isAfter(now)) {
                throw new InvalidCredentialsException();
            }
            credential.resetFailedLoginAttempts();
        }

        if (!matches) {
            credential.recordFailedLogin();
            if (credential.getFailedLoginAttempts() >= identityProperties.maxFailedLoginAttempts()) {
                credential.lockUntil(now.plus(identityProperties.loginLockoutDuration()));
            }
            throw new InvalidCredentialsException();
        }

        credential.resetFailedLoginAttempts();
        return createSession(user, UUID.randomUUID(), now);
    }

    @Override
    @Transactional(noRollbackFor = RefreshTokenReuseException.class)
    public IssuedSession refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new InvalidIdentityTokenException();
        }
        String hash = tokenGenerator.hashToken(rawRefreshToken);
        UUID userId = refreshTokenRepository.findUserIdByTokenHash(hash)
                .orElseThrow(InvalidIdentityTokenException::new);
        IdentityUser user = lockUser(userId);
        RefreshToken current = refreshTokenRepository.findByTokenHashForUpdate(hash)
                .orElseThrow(InvalidIdentityTokenException::new);

        if (current.isRevoked() && current.getReplacedByToken() != null) {
            Instant now = clock.instant();
            refreshTokenRepository.findAllByFamilyIdForUpdate(current.getFamilyId())
                    .forEach(token -> token.revoke(now));
            throw new RefreshTokenReuseException();
        }
        if (!current.getUser().getId().equals(user.getId())
                || user.getStatus() != IdentityUserStatus.ACTIVE
                || !current.isUsable(clock.instant())) {
            throw new InvalidIdentityTokenException();
        }

        Instant now = clock.instant();
        String rawReplacement = generateOpaqueToken();
        RefreshToken replacement = new RefreshToken(
                user,
                tokenGenerator.hashToken(rawReplacement),
                current.getFamilyId(),
                now.plus(identityProperties.refreshTokenTtl())
        );
        refreshTokenRepository.saveAndFlush(replacement);
        current.rotate(replacement, now);
        return issuedSession(
                user.getId(),
                current.getFamilyId(),
                rawReplacement,
                now,
                replacement.getExpiresAt()
        );
    }

    @Override
    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String hash = tokenGenerator.hashToken(rawRefreshToken);
        refreshTokenRepository.findUserIdByTokenHash(hash).ifPresent(userId -> {
            lockUser(userId);
            refreshTokenRepository.findByTokenHashForUpdate(hash)
                    .ifPresent(token -> token.revoke(clock.instant()));
        });
    }

    @Override
    @Transactional
    public void logoutAll(UUID userId) {
        lockUser(userId);
        Instant now = clock.instant();
        refreshTokenRepository.findAllActiveByUserIdForUpdate(userId)
                .forEach(token -> token.revoke(now));
    }

    @Override
    @Transactional
    public void revokeSession(UUID userId, UUID familyId) {
        lockUser(userId);
        List<RefreshToken> family = refreshTokenRepository.findAllByFamilyIdForUpdate(familyId);
        if (family.isEmpty() || family.stream().anyMatch(token -> !token.getUser().getId().equals(userId))) {
            throw new ResourceNotFoundException("Session was not found.");
        }
        Instant now = clock.instant();
        family.forEach(token -> token.revoke(now));
    }

    @Override
    @Transactional
    public void forgotPassword(String email, String throttleKey) {
        if (!requestThrottle.allow("reset:" + throttleKey)) {
            throw new RateLimitExceededException();
        }
        String normalizedEmail = IdentityEmailNormalizer.normalize(email);
        userRepository.findByNormalizedEmailForUpdate(normalizedEmail)
                .filter(user -> user.getStatus() == IdentityUserStatus.ACTIVE)
                .ifPresent(user -> {
                    Instant now = clock.instant();
                    invalidateResetTokens(user.getId(), now);
                    String rawToken = tokenGenerator.generateToken();
                    resetTokenRepository.save(new PasswordResetToken(
                            user,
                            tokenGenerator.hashToken(rawToken),
                            now.plus(identityProperties.passwordResetTtl())
                    ));
                    afterCommitExecutor.execute(() ->
                            passwordResetSender.sendPasswordResetEmail(user.getEmail(), rawToken));
                });
    }

    @Override
    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        validatePassword(newPassword);
        String hash = tokenGenerator.hashToken(rawToken);
        UUID userId = resetTokenRepository.findUserIdByTokenHash(hash)
                .orElseThrow(InvalidIdentityTokenException::new);
        IdentityUser user = lockUser(userId);
        PasswordResetToken token = resetTokenRepository.findByTokenHashForUpdate(hash)
                .orElseThrow(InvalidIdentityTokenException::new);

        if (!token.getUser().getId().equals(user.getId())
                || !token.isUsable(clock.instant())
                || user.getStatus() != IdentityUserStatus.ACTIVE) {
            throw new InvalidIdentityTokenException();
        }

        var credential = credentialRepository.findByUserIdForUpdate(user.getId())
                .orElseThrow(InvalidIdentityTokenException::new);
        Instant now = clock.instant();
        token.consume(now);
        credential.changePassword(passwordEncoder.encode(newPassword), now);
        refreshTokenRepository.findAllActiveByUserIdForUpdate(user.getId())
                .forEach(refreshToken -> refreshToken.revoke(now));
    }

    private IssuedSession createSession(IdentityUser user, UUID familyId, Instant now) {
        String rawRefreshToken = generateOpaqueToken();
        refreshTokenRepository.save(new RefreshToken(
                user,
                tokenGenerator.hashToken(rawRefreshToken),
                familyId,
                now.plus(identityProperties.refreshTokenTtl())
        ));
        return issuedSession(
                user.getId(),
                familyId,
                rawRefreshToken,
                now,
                now.plus(identityProperties.refreshTokenTtl())
        );
    }

    private IssuedSession issuedSession(
            UUID userId,
            UUID familyId,
            String rawRefreshToken,
            Instant now,
            Instant refreshExpiresAt
    ) {
        long accessSeconds = jwtProperties.accessTokenTtl().toSeconds();
        Instant accessExpiresAt = now.plusSeconds(accessSeconds);
        return new IssuedSession(
                new LoginResponse(
                        jwtService.generateAccessToken(userId, familyId),
                        "Bearer",
                        accessSeconds,
                        accessExpiresAt,
                        familyId
                ),
                rawRefreshToken,
                refreshExpiresAt
        );
    }

    private String generateOpaqueToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private IdentityUser lockUser(UUID userId) {
        return userRepository.findByIdForUpdate(userId)
                .orElseThrow(InvalidIdentityTokenException::new);
    }

    private void invalidateVerificationTokens(UUID userId, Instant now) {
        verificationTokenRepository.findAllUnconsumedByUserIdForUpdate(userId)
                .forEach(token -> token.consume(now));
    }

    private void invalidateResetTokens(UUID userId, Instant now) {
        resetTokenRepository.findAllUnconsumedByUserIdForUpdate(userId)
                .forEach(token -> token.consume(now));
    }

    private static void validatePassword(String password) {
        IdentityPasswordPolicy.validate(password);
    }

    private boolean matchesPassword(String password, String passwordHash) {
        return password.getBytes(StandardCharsets.UTF_8).length <= 72
                && passwordEncoder.matches(password, passwordHash);
    }
}
