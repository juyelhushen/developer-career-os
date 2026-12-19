package com.developercareeros.api.identity.repository;

import com.developercareeros.api.identity.entity.IdentityUserRole;
import com.developercareeros.api.identity.entity.IdentityUserRoleId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface IdentityUserRoleRepository
        extends JpaRepository<IdentityUserRole, IdentityUserRoleId> {

    List<IdentityUserRole> findAllByUserId(UUID userId);

    boolean existsByUserIdAndRoleRoleCode(UUID userId, String roleCode);
}