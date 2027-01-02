package com.developercareeros.api.resume.repository;

import com.developercareeros.api.resume.domain.ResumeExtraction;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ResumeExtractionRepository extends JpaRepository<ResumeExtraction, UUID> {
    Optional<ResumeExtraction> findByResumeDocumentIdAndUserId(
            UUID resumeDocumentId,
            UUID userId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select extraction from ResumeExtraction extraction
            where extraction.id = :id
              and extraction.userId = :userId
            """)
    Optional<ResumeExtraction> findByIdAndUserIdForUpdate(
            @Param("id") UUID id,
            @Param("userId") UUID userId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select extraction from ResumeExtraction extraction
            where extraction.resumeDocumentId = :resumeDocumentId
              and extraction.userId = :userId
            """)
    Optional<ResumeExtraction> findByDocumentAndUserForUpdate(
            @Param("resumeDocumentId") UUID resumeDocumentId,
            @Param("userId") UUID userId
    );
}
