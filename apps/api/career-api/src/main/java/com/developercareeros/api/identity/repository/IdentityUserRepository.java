package com.developercareeros.api.identity.repository;

import com.developercareeros.api.identity.entity.IdentityUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface IdentityUserRepository
        extends JpaRepository<IdentityUser, UUID> {

    Optional<IdentityUser> findByNormalizedEmail(String normalizedEmail);

    boolean existsByNormalizedEmail(String normalizedEmail);
}