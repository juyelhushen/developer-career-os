package com.developercareeros.api.identity.entity;

import com.developercareeros.api.identity.enums.IdentityUserStatus;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
        name = "identity_users",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_identity_users_normalized_email",
                        columnNames = "normalized_email"
                )
        }
)

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@EntityListeners(AuditingEntityListener.class)
public class IdentityUser {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 320)
    private String email;

    @Column(name = "normalized_email", nullable = false, length = 320)
    private String normalizedEmail;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private IdentityUserStatus status;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public IdentityUser(String email) {
        this.email = email.trim();
        this.normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        this.status = IdentityUserStatus.PENDING_VERIFICATION;
    }

    public void activate(Instant verifiedAt) {
        if (this.status != IdentityUserStatus.PENDING_VERIFICATION) {
            throw new IllegalStateException(
                    "Only pending users can be activated"
            );
        }

        this.status = IdentityUserStatus.ACTIVE;
        this.emailVerifiedAt = Objects.requireNonNull(verifiedAt);
    }

    public void disable() {
        this.status = IdentityUserStatus.DISABLED;
    }
}
