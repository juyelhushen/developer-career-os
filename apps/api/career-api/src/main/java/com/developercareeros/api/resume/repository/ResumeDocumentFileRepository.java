package com.developercareeros.api.resume.repository;

import com.developercareeros.api.resume.domain.ResumeDocumentFile;
import com.developercareeros.api.resume.domain.ResumeKind;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface ResumeDocumentFileRepository extends JpaRepository<ResumeDocumentFile, UUID> {
    Optional<ResumeDocumentFile> findByResumeDocumentIdAndUserIdAndKind(UUID resumeDocumentId, UUID userId,
                                                                        ResumeKind kind);
    List<ResumeDocumentFile> findAllByResumeDocumentIdAndUserIdAndKind(
            UUID resumeDocumentId,
            UUID userId,
            ResumeKind kind
    );
    boolean existsByStorageObjectId(UUID storageObjectId);
}
