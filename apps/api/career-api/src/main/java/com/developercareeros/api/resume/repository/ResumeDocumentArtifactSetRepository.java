package com.developercareeros.api.resume.repository;

import com.developercareeros.api.resume.domain.ResumeDocumentArtifactSet;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ResumeDocumentArtifactSetRepository extends JpaRepository<ResumeDocumentArtifactSet, UUID> {
    Optional<ResumeDocumentArtifactSet> findByResumeDocumentIdAndUserId(UUID resumeDocumentId, UUID userId);
}

