package com.developercareeros.api.identity.entity;

import com.developercareeros.api.identity.enums.IdentityUserStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IdentityEntityTests {

    private static final Instant NOW = Instant.parse("2026-01-02T03:04:05Z");

    @Test
    void newIdentityUserStartsPendingAndNormalizesItsEmail() {
        var user = new IdentityUser("  Ada.Lovelace@Example.COM  ");

        assertThat(user.getStatus()).isEqualTo(IdentityUserStatus.PENDING_VERIFICATION);
        assertThat(user.getEmail()).isEqualTo("Ada.Lovelace@Example.COM");
        assertThat(user.getNormalizedEmail()).isEqualTo("ada.lovelace@example.com");
    }

    @Test
    void identityUserActivationSetsStatusAndVerificationTimestamp() {
        var user = new IdentityUser("ada@example.com");

        user.activate(NOW);

        assertThat(user.getStatus()).isEqualTo(IdentityUserStatus.ACTIVE);
        assertThat(user.getEmailVerifiedAt()).isEqualTo(NOW);
    }

    @ParameterizedTest
    @EnumSource(value = IdentityUserStatus.class, names = {"ACTIVE", "DISABLED"})
    void identityUserRejectsActivationFromNonPendingStatuses(IdentityUserStatus status) {
        var user = new IdentityUser("ada@example.com");
        user.activate(NOW);
        if (status == IdentityUserStatus.DISABLED) {
            user.disable();
        }

        assertThatThrownBy(() -> user.activate(NOW.plusSeconds(1)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(user.getStatus()).isEqualTo(status);
    }

    @Test
    void identityUserDisableChangesStatus() {
        var user = new IdentityUser("ada@example.com");

        user.disable();

        assertThat(user.getStatus()).isEqualTo(IdentityUserStatus.DISABLED);
    }

    @Test
    void identityUserRejectsNullEmailAndVerificationTimestamp() {
        assertThatNullPointerException().isThrownBy(() -> new IdentityUser(null));

        var user = new IdentityUser("ada@example.com");
        assertThatNullPointerException().isThrownBy(() -> user.activate(null));
    }

    @Test
    void userCredentialStartsWithNoFailedLoginsAndRequiresUserAndPassword() {
        var user = new IdentityUser("ada@example.com");
        var credential = new UserCredential(user, "initial-hash");

        assertThat(credential.getFailedLoginAttempts()).isZero();
        assertThat(credential.getUser()).isSameAs(user);
        assertThatNullPointerException().isThrownBy(() -> new UserCredential(null, "hash"));
        assertThatNullPointerException().isThrownBy(() -> new UserCredential(user, null));
    }

    @Test
    void passwordChangeUpdatesHashAndTimeAndClearsFailureState() {
        var credential = new UserCredential(new IdentityUser("ada@example.com"), "old-hash");
        credential.recordFailedLogin();
        credential.lockUntil(NOW.plusSeconds(300));

        credential.changePassword("new-hash", NOW);

        assertThat(credential.getPasswordHash()).isEqualTo("new-hash");
        assertThat(credential.getPasswordChangedAt()).isEqualTo(NOW);
        assertThat(credential.getFailedLoginAttempts()).isZero();
        assertThat(credential.getLockedUntil()).isNull();
    }

    @Test
    void passwordChangeRejectsNullHashAndTimestamp() {
        var credential = new UserCredential(new IdentityUser("ada@example.com"), "old-hash");

        assertThatNullPointerException().isThrownBy(() -> credential.changePassword(null, NOW));
        assertThatNullPointerException().isThrownBy(() -> credential.changePassword("new-hash", null));
    }

    @Test
    void failedLoginIncrementsAttemptsAndResetClearsAttemptsAndLockout() {
        var credential = new UserCredential(new IdentityUser("ada@example.com"), "hash");
        credential.recordFailedLogin();
        credential.recordFailedLogin();
        credential.lockUntil(NOW.plusSeconds(60));

        assertThat(credential.getFailedLoginAttempts()).isEqualTo(2);
        assertThat(credential.getLockedUntil()).isEqualTo(NOW.plusSeconds(60));

        credential.resetFailedLoginAttempts();

        assertThat(credential.getFailedLoginAttempts()).isZero();
        assertThat(credential.getLockedUntil()).isNull();
    }

    @Test
    void lockUntilRecordsTheRequestedTimestampAndRejectsNull() {
        var credential = new UserCredential(new IdentityUser("ada@example.com"), "hash");

        credential.lockUntil(NOW);

        assertThat(credential.getLockedUntil()).isEqualTo(NOW);
        assertThatNullPointerException().isThrownBy(() -> credential.lockUntil(null));
    }

    @Test
    void refreshTokenReportsExpirationRevocationAndUsability() {
        var token = refreshToken("token-1", NOW.plusSeconds(60));

        assertThat(token.isExpired(NOW)).isFalse();
        assertThat(token.isUsable(NOW)).isTrue();
        assertThat(token.isExpired(NOW.plusSeconds(60))).isTrue();
        assertThat(token.isUsable(NOW.plusSeconds(60))).isFalse();

        token.revoke(NOW);

        assertThat(token.isRevoked()).isTrue();
        assertThat(token.isUsable(NOW.minusSeconds(1))).isFalse();
    }

    @Test
    void refreshTokenRotationRecordsUseRevocationAndReplacement() {
        var token = refreshToken("token-1", NOW.plusSeconds(600));
        var replacement = refreshToken("token-2", NOW.plusSeconds(1200));

        token.rotate(replacement, NOW);

        assertThat(token.getLastUsedAt()).isEqualTo(NOW);
        assertThat(token.getRevokedAt()).isEqualTo(NOW);
        assertThat(token.getReplacedByToken()).isSameAs(replacement);
        assertThat(token.isUsable(NOW)).isFalse();
        assertThatNullPointerException().isThrownBy(() -> refreshToken("token-3", NOW.plusSeconds(1200))
                .rotate(null, NOW));
        assertThatNullPointerException().isThrownBy(() -> refreshToken("token-4", NOW.plusSeconds(1200))
                .rotate(replacement, null));
    }

    @Test
    void refreshTokenRejectsRotationAfterRevocation() {
        var token = refreshToken("token-1", NOW.plusSeconds(600));
        token.revoke(NOW);

        assertThatThrownBy(() -> token.rotate(refreshToken("token-2", NOW.plusSeconds(1200)), NOW))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Refresh token is already revoked");
    }

    @Test
    void refreshTokenManualRevocationIsIdempotentAndRejectsNull() {
        var token = refreshToken("token-1", NOW.plusSeconds(60));
        token.revoke(NOW);
        token.revoke(NOW.plusSeconds(1));

        assertThat(token.getRevokedAt()).isEqualTo(NOW);
        assertThatNullPointerException().isThrownBy(() -> refreshToken("token-2", NOW.plusSeconds(60)).revoke(null));
    }

    @Test
    void emailVerificationTokenTracksExpiryConsumptionAndUsability() {
        var token = new EmailVerificationToken(
                new IdentityUser("ada@example.com"), "email-token", NOW.plusSeconds(60)
        );

        assertThat(token.isExpired(NOW)).isFalse();
        assertThat(token.isUsable(NOW)).isTrue();
        assertThat(token.isExpired(NOW.plusSeconds(60))).isTrue();

        token.consume(NOW);

        assertThat(token.isConsumed()).isTrue();
        assertThat(token.getConsumedAt()).isEqualTo(NOW);
        assertThat(token.isUsable(NOW)).isFalse();
        assertThatNullPointerException().isThrownBy(() -> new EmailVerificationToken(
                new IdentityUser("grace@example.com"), "null-consume", NOW.plusSeconds(60)
        ).consume(null));
        assertThatThrownBy(() -> token.consume(NOW.plusSeconds(1)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Token has already been consumed");
    }

    @Test
    void passwordResetTokenTracksExpiryConsumptionAndUsability() {
        var token = new PasswordResetToken(
                new IdentityUser("ada@example.com"), "reset-token", NOW.plusSeconds(60)
        );

        assertThat(token.isExpired(NOW)).isFalse();
        assertThat(token.isUsable(NOW)).isTrue();
        assertThat(token.isExpired(NOW.plusSeconds(60))).isTrue();

        token.consume(NOW);

        assertThat(token.isConsumed()).isTrue();
        assertThat(token.getConsumedAt()).isEqualTo(NOW);
        assertThat(token.isUsable(NOW)).isFalse();
        assertThatNullPointerException().isThrownBy(() -> new PasswordResetToken(
                new IdentityUser("grace@example.com"), "null-consume", NOW.plusSeconds(60)
        ).consume(null));
        assertThatThrownBy(() -> token.consume(NOW.plusSeconds(1)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Token has already been consumed");
    }

    @Test
    void tokenEntitiesRejectNullUserHashAndExpiration() {
        assertThatNullPointerException().isThrownBy(() -> new EmailVerificationToken(null, "hash", NOW));
        assertThatNullPointerException().isThrownBy(() ->
                new EmailVerificationToken(new IdentityUser("ada@example.com"), null, NOW));
        assertThatNullPointerException().isThrownBy(() ->
                new PasswordResetToken(new IdentityUser("ada@example.com"), "hash", null));
        assertThatNullPointerException().isThrownBy(() ->
                new RefreshToken(null, "hash", UUID.randomUUID(), NOW));
        assertThatNullPointerException().isThrownBy(() ->
                new RefreshToken(new IdentityUser("ada@example.com"), "hash", null, NOW));
        assertThatNullPointerException().isThrownBy(() ->
                new RefreshToken(new IdentityUser("ada@example.com"), "hash", UUID.randomUUID(), null));
    }

    private RefreshToken refreshToken(String hash, Instant expiresAt) {
        return new RefreshToken(
                new IdentityUser("ada@example.com"), hash, UUID.fromString("11111111-1111-1111-1111-111111111111"), expiresAt
        );
    }
}
