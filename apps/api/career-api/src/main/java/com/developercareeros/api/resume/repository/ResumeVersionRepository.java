package com.developercareeros.api.resume.repository;

import com.developercareeros.api.resume.domain.ResumeVersion;
import com.developercareeros.api.resume.domain.ResumeVersionStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ResumeVersionRepository extends Repository<ResumeVersion, UUID> {
    ResumeVersion saveAndFlush(ResumeVersion version);
    Optional<ResumeVersion> findByIdAndResumeIdAndResumeUserId(UUID id, UUID resumeId, UUID userId);
    Optional<ResumeVersion> findByResumeIdAndResumeUserIdAndVersionNumber(UUID resumeId, UUID userId, int number);
    Optional<ResumeVersion> findByIdAndResumeIdAndResumeUserIdAndStatus(UUID id, UUID resumeId, UUID userId, ResumeVersionStatus status);
    List<ResumeVersion> findByResumeIdAndResumeUserIdOrderByVersionNumberAsc(UUID resumeId, UUID userId);

    @Query("select coalesce(max(v.versionNumber), 0) from ResumeVersion v where v.resume.id = :resumeId and v.resume.userId = :userId")
    int lastVersionNumber(@Param("resumeId") UUID resumeId, @Param("userId") UUID userId);
}
