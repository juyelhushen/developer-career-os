package com.developercareeros.api.identity.repository;

import com.developercareeros.api.identity.entity.IdentityRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface IdentityRoleRepository
        extends JpaRepository<IdentityRole, String> {

    Optional<IdentityRole> findByRoleCode(String roleCode);
}