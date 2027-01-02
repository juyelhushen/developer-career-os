package com.developercareeros.api.resume.repository;

import com.developercareeros.api.resume.domain.ResumeDocument;
import com.developercareeros.api.resume.domain.ResumeKind;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;
import java.util.UUID;
import com.developercareeros.api.resume.domain.ResumeLifecycleState;

public interface ResumeDocumentRepository extends JpaRepository<ResumeDocument, UUID> {
    Optional<ResumeDocument> findByIdAndUserIdAndKind(UUID id, UUID userId, ResumeKind kind);
    List<ResumeDocument> findByUserIdAndKindAndLifecycleState(
            UUID userId,
            ResumeKind kind,
            ResumeLifecycleState lifecycleState
    );
}
