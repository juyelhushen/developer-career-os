package com.developercareeros.api.identity.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "identity_user_roles")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class IdentityUserRole {

    @EmbeddedId
    private IdentityUserRoleId id;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("userId")
    @JoinColumn(name = "user_id", nullable = false)
    private IdentityUser user;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("roleCode")
    @JoinColumn(name = "role_code", nullable = false)
    private IdentityRole role;

    @Column(name = "assigned_at", nullable = false, updatable = false)
    private Instant assignedAt;

    public IdentityUserRole(IdentityUser user, IdentityRole role) {
        this.user = Objects.requireNonNull(user);
        this.role = Objects.requireNonNull(role);
        this.id = new IdentityUserRoleId(user.getId(), role.getRoleCode());
        this.assignedAt = Instant.now();
    }
}
