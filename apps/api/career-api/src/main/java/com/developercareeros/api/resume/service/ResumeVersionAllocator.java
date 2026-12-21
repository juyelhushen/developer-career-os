package com.developercareeros.api.resume.service;

import com.developercareeros.api.common.exception.BusinessException;
import com.developercareeros.api.common.exception.ResourceNotFoundException;
import com.developercareeros.api.resume.domain.ResumeVersion;
import com.developercareeros.api.resume.domain.ResumeVersionOrigin;
import com.developercareeros.api.resume.domain.ResumeVersionStatus;
import com.developercareeros.api.resume.repository.ResumeRepository;
import com.developercareeros.api.resume.repository.ResumeVersionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Set;
import java.util.UUID;

@Service
public class ResumeVersionAllocator {
    private static final Set<String> TYPES = Set.of("application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
    private final ResumeRepository resumes;
    private final ResumeVersionRepository versions;

    public ResumeVersionAllocator(ResumeRepository resumes, ResumeVersionRepository versions) {
        this.resumes = resumes;
        this.versions = versions;
    }

    @Transactional
    public UUID allocate(UUID userId, UUID resumeId, ResumeVersionOrigin origin, String filename, String storageKey,
                         String contentType, long size, String checksum, ResumeVersionStatus status) {
        if (origin == null || status == null || filename == null || filename.isBlank() || filename.length() > 255
                || storageKey == null || storageKey.isBlank() || storageKey.length() > 1024
                || contentType == null || !TYPES.contains(contentType) || size < 1 || size > 10485760
                || checksum == null || !checksum.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Complete valid file metadata is required.");
        }
        var resume = resumes.findWithLockByIdAndUserId(resumeId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Resume not found."));
        if (resume.getArchivedAt() != null) {
            throw new BusinessException("RESUME_ARCHIVED", "Archived resumes cannot receive new versions.");
        }
        int next = Math.addExact(versions.lastVersionNumber(resumeId, userId), 1);
        return versions.saveAndFlush(new ResumeVersion(resume, next, origin, filename, storageKey, contentType,
                size, checksum, status)).getId();
    }
}
