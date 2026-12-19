package com.developercareeros.api.identity.repository;

import com.developercareeros.api.identity.entity.UserCredential;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserCredentialRepository
        extends JpaRepository<UserCredential, UUID> {

    Optional<UserCredential> findByUserId(UUID userId);
}