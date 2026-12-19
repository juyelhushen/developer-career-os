package com.developercareeros.api.identity.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.util.UUID;

@Getter
@Embeddable
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class IdentityUserRoleId {

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "role_code")
    private String roleCode;
}
