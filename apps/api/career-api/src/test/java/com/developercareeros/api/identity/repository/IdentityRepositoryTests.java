package com.developercareeros.api.identity.repository;

import com.developercareeros.api.careerprofile.config.JpaAuditingConfig;
import com.developercareeros.api.identity.entity.EmailVerificationToken;
import com.developercareeros.api.identity.entity.IdentityRole;
import com.developercareeros.api.identity.entity.IdentityUser;
import com.developercareeros.api.identity.entity.IdentityUserRole;
import com.developercareeros.api.identity.entity.IdentityUserRoleId;
import com.developercareeros.api.identity.entity.PasswordResetToken;
import com.developercareeros.api.identity.entity.RefreshToken;
import com.developercareeros.api.identity.entity.UserCredential;
import com.developercareeros.api.identity.enums.IdentityUserStatus;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:identity-repository-tests;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
@Import(JpaAuditingConfig.class)
class IdentityRepositoryTests {

    private static final Instant NOW = Instant.parse("2026-02-03T04:05:06Z");

    @Autowired
    private IdentityUserRepository identityUserRepository;

    @Autowired
    private UserCredentialRepository userCredentialRepository;

    @Autowired
    private IdentityRoleRepository identityRoleRepository;

    @Autowired
    private IdentityUserRoleRepository identityUserRoleRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private EmailVerificationTokenRepository emailVerificationTokenRepository;

    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void insertRolesForRepositoryLookups() {
        jdbcTemplate.update(
                "insert into identity_roles (role_code, description, created_at) values (?, ?, ?)",
                "USER", "Standard user", NOW
        );
        jdbcTemplate.update(
                "insert into identity_roles (role_code, description, created_at) values (?, ?, ?)",
                "ADMIN", "Administrator", NOW
        );
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void identityUserPersistsUuidNormalizedEmailStatusAndAuditTimestamps() {
        var user = identityUserRepository.saveAndFlush(new IdentityUser(" Ada@Example.COM "));

        assertThat(user.getId()).isNotNull();
        assertThat(user.getNormalizedEmail()).isEqualTo("ada@example.com");
        assertThat(user.getStatus()).isEqualTo(IdentityUserStatus.PENDING_VERIFICATION);
        assertThat(user.getCreatedAt()).isNotNull();
        assertThat(user.getUpdatedAt()).isNotNull();
        assertThat(jdbcTemplate.queryForObject(
                "select status from identity_users where id = ?", String.class, user.getId()
        )).isEqualTo("PENDING_VERIFICATION");

        entityManager.clear();
        var loaded = identityUserRepository.findByNormalizedEmail("ada@example.com").orElseThrow();
        assertThat(loaded.getId()).isEqualTo(user.getId());
        assertThat(loaded.getStatus()).isEqualTo(IdentityUserStatus.PENDING_VERIFICATION);
    }

    @Test
    void identityUserRejectsDuplicateNormalizedEmail() {
        identityUserRepository.saveAndFlush(new IdentityUser("ada@example.com"));

        assertThatThrownBy(() -> identityUserRepository.saveAndFlush(new IdentityUser(" ADA@EXAMPLE.COM ")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void userCredentialUsesIdentityUserSharedPrimaryKeyAndLoadsByUserId() {
        var user = identityUserRepository.saveAndFlush(new IdentityUser("credential@example.com"));
        var credential = userCredentialRepository.saveAndFlush(new UserCredential(user, "password-hash"));

        assertThat(credential.getUserId()).isEqualTo(user.getId());
        assertThat(credential.getUser().getId()).isEqualTo(user.getId());

        entityManager.clear();
        var loaded = userCredentialRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(loaded.getUserId()).isEqualTo(user.getId());
        assertThat(loaded.getPasswordHash()).isEqualTo("password-hash");
    }

    @Test
    void identityRoleRepositoryRetrievesUserAndAdminRoles() {
        var userRole = identityRoleRepository.findByRoleCode("USER").orElseThrow();
        var adminRole = identityRoleRepository.findByRoleCode("ADMIN").orElseThrow();

        assertThat(userRole.getRoleCode()).isEqualTo("USER");
        assertThat(userRole.getDescription()).isEqualTo("Standard user");
        assertThat(userRole.getCreatedAt()).isNotNull();
        assertThat(adminRole.getRoleCode()).isEqualTo("ADMIN");
    }

    @Test
    void identityUserRolePersistsEmbeddedIdRelationshipsAndAssignedTimestamp() {
        var user = identityUserRepository.saveAndFlush(new IdentityUser("roles@example.com"));
        var role = identityRoleRepository.findByRoleCode("USER").orElseThrow();

        var assignment = identityUserRoleRepository.saveAndFlush(new IdentityUserRole(user, role));

        assertThat(assignment.getId()).isEqualTo(new IdentityUserRoleId(user.getId(), "USER"));
        assertThat(assignment.getUser().getId()).isEqualTo(user.getId());
        assertThat(assignment.getRole().getRoleCode()).isEqualTo("USER");
        assertThat(assignment.getAssignedAt()).isNotNull();
        assertThat(identityUserRoleRepository.findAllByUserId(user.getId()))
                .extracting(a -> a.getRole().getRoleCode())
                .containsExactly("USER");
        assertThat(identityUserRoleRepository.existsByUserIdAndRoleRoleCode(user.getId(), "USER")).isTrue();
        assertThat(identityUserRoleRepository.existsByUserIdAndRoleRoleCode(user.getId(), "ADMIN")).isFalse();
    }

    @Test
    void identityUserRoleRejectsDuplicateCompositeKeyAssignment() {
        var user = identityUserRepository.saveAndFlush(new IdentityUser("duplicate-role@example.com"));
        identityUserRoleRepository.saveAndFlush(new IdentityUserRole(
                user, identityRoleRepository.findByRoleCode("USER").orElseThrow()
        ));

        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into identity_user_roles (user_id, role_code, assigned_at) values (?, ?, ?)",
                user.getId(), "USER", NOW
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void refreshTokensAreFoundByHashFamilyAndNonRevokedUser() {
        var user = identityUserRepository.saveAndFlush(new IdentityUser("refresh@example.com"));
        var familyId = UUID.fromString("22222222-2222-2222-2222-222222222222");
        var first = refreshTokenRepository.saveAndFlush(
                new RefreshToken(user, "refresh-hash-1", familyId, NOW.plusSeconds(3600))
        );
        var second = refreshTokenRepository.saveAndFlush(
                new RefreshToken(user, "refresh-hash-2", familyId, NOW.plusSeconds(7200))
        );
        var otherFamily = refreshTokenRepository.saveAndFlush(
                new RefreshToken(user, "refresh-hash-3", UUID.randomUUID(), NOW.plusSeconds(7200))
        );
        first.revoke(NOW);
        refreshTokenRepository.saveAndFlush(first);
        entityManager.clear();

        assertThat(refreshTokenRepository.findByTokenHash("refresh-hash-2")).isPresent();
        assertThat(refreshTokenRepository.findAllByFamilyId(familyId))
                .extracting(RefreshToken::getTokenHash)
                .containsExactlyInAnyOrder("refresh-hash-1", "refresh-hash-2");
        assertThat(refreshTokenRepository.findAllByUserIdAndRevokedAtIsNull(user.getId()))
                .extracting(RefreshToken::getId)
                .containsExactlyInAnyOrder(second.getId(), otherFamily.getId());
    }

    @Test
    void refreshTokenReplacementAndTokenUserForeignKeysPersist() {
        var user = identityUserRepository.saveAndFlush(new IdentityUser("rotation@example.com"));
        var familyId = UUID.fromString("33333333-3333-3333-3333-333333333333");
        var replacement = refreshTokenRepository.saveAndFlush(new RefreshToken(
                user, "replacement-hash", familyId, NOW.plusSeconds(7200)
        ));
        var original = refreshTokenRepository.saveAndFlush(new RefreshToken(
                user, "original-hash", familyId, NOW.plusSeconds(3600)
        ));
        original.rotate(replacement, NOW);
        refreshTokenRepository.saveAndFlush(original);
        entityManager.clear();

        var reloaded = refreshTokenRepository.findByTokenHash("original-hash").orElseThrow();
        assertThat(reloaded.getId()).isNotNull();
        assertThat(reloaded.getUser().getId()).isEqualTo(user.getId());
        assertThat(reloaded.getExpiresAt()).isEqualTo(NOW.plusSeconds(3600));
        assertThat(reloaded.getLastUsedAt()).isEqualTo(NOW);
        assertThat(reloaded.getRevokedAt()).isEqualTo(NOW);
        assertThat(reloaded.getReplacedByToken().getId()).isEqualTo(replacement.getId());

        emailVerificationTokenRepository.saveAndFlush(new EmailVerificationToken(
                user, "mapped-verification-hash", NOW.plusSeconds(3600)
        ));
        passwordResetTokenRepository.saveAndFlush(new PasswordResetToken(
                user, "mapped-reset-hash", NOW.plusSeconds(3600)
        ));
        entityManager.flush();
        entityManager.clear();

        assertThat(emailVerificationTokenRepository.findByTokenHash("mapped-verification-hash").orElseThrow())
                .satisfies(token -> {
                    assertThat(token.getId()).isNotNull();
                    assertThat(token.getUser().getId()).isEqualTo(user.getId());
                    assertThat(token.getExpiresAt()).isEqualTo(NOW.plusSeconds(3600));
                    assertThat(token.getCreatedAt()).isNotNull();
                });
        assertThat(passwordResetTokenRepository.findByTokenHash("mapped-reset-hash").orElseThrow())
                .satisfies(token -> {
                    assertThat(token.getId()).isNotNull();
                    assertThat(token.getUser().getId()).isEqualTo(user.getId());
                    assertThat(token.getExpiresAt()).isEqualTo(NOW.plusSeconds(3600));
                    assertThat(token.getCreatedAt()).isNotNull();
                });
    }

    @Test
    void refreshTokenHashUniqueConstraintIsEnforced() {
        var user = identityUserRepository.saveAndFlush(new IdentityUser("unique-token@example.com"));
        var familyId = UUID.randomUUID();
        refreshTokenRepository.saveAndFlush(new RefreshToken(
                user, "unique-refresh-hash", familyId, NOW.plusSeconds(3600)
        ));

        assertThatThrownBy(() -> refreshTokenRepository.saveAndFlush(new RefreshToken(
                user, "unique-refresh-hash", familyId, NOW.plusSeconds(7200)
        ))).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void verificationAndResetTokenRepositoriesRetrieveTokensByHash() {
        var user = identityUserRepository.saveAndFlush(new IdentityUser("tokens@example.com"));
        var emailToken = emailVerificationTokenRepository.saveAndFlush(
                new EmailVerificationToken(user, "verification-hash", NOW.plusSeconds(3600))
        );
        var resetToken = passwordResetTokenRepository.saveAndFlush(
                new PasswordResetToken(user, "reset-hash", NOW.plusSeconds(3600))
        );
        entityManager.clear();

        assertThat(emailVerificationTokenRepository.findByTokenHash("verification-hash"))
                .get()
                .extracting(EmailVerificationToken::getId)
                .isEqualTo(emailToken.getId());
        assertThat(passwordResetTokenRepository.findByTokenHash("reset-hash"))
                .get()
                .extracting(PasswordResetToken::getId)
                .isEqualTo(resetToken.getId());
        assertThat(emailToken.getId()).isNotNull();
        assertThat(resetToken.getId()).isNotNull();
    }
}
