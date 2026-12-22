package com.developercareeros.api.resume.service;

import com.developercareeros.api.common.exception.BusinessException;
import com.developercareeros.api.common.exception.ResourceNotFoundException;
import com.developercareeros.api.resume.domain.Resume;
import com.developercareeros.api.resume.domain.ResumeVersionStatus;
import com.developercareeros.api.resume.dto.*;
import com.developercareeros.api.resume.repository.ResumeRepository;
import com.developercareeros.api.resume.repository.ResumeVersionRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.OptimisticLockException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.MultiValueMap;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Service
public class ResumeService {
    private final ResumeRepository resumes;
    private final ResumeVersionRepository versions;
    private final EntityManager entityManager;

    public ResumeService(ResumeRepository resumes, ResumeVersionRepository versions, EntityManager entityManager) {
        this.resumes = resumes;
        this.versions = versions;
        this.entityManager = entityManager;
    }

    @Transactional
    public ResumeResponse create(UUID userId, ResumeRequest request) {
        return ResumeResponse.from(resumes.saveAndFlush(new Resume(userId, request.title().trim())));
    }

    @Transactional(readOnly = true)
    public ResumePageResponse list(UUID userId, MultiValueMap<String, String> parameters) {
        if (parameters.keySet().stream().anyMatch(key -> !Set.of("page", "size", "archived").contains(key))
                || parameters.values().stream().anyMatch(values -> values.size() != 1)) throw invalidParameters();
        int page = number(parameters.getFirst("page"), 0);
        int size = number(parameters.getFirst("size"), 20);
        if (size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) throw invalidParameters();
        String archived = parameters.getFirst("archived");
        if (archived != null && !archived.equals("true") && !archived.equals("false")) throw invalidParameters();
        var pageable = PageRequest.of(page, size);
        var result = "true".equals(archived)
                ? resumes.findByUserIdAndArchivedAtIsNotNullOrderByUpdatedAtDescIdDesc(userId, pageable)
                : resumes.findByUserIdAndArchivedAtIsNullOrderByUpdatedAtDescIdDesc(userId, pageable);
        return new ResumePageResponse(result.getContent().stream().map(ResumeResponse::from).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ResumeDetailResponse get(UUID userId, UUID resumeId) {
        Resume resume = owned(userId, resumeId);
        return new ResumeDetailResponse(ResumeResponse.from(resume),
                versions.findByResumeIdAndResumeUserIdOrderByVersionNumberAsc(resumeId, userId).stream()
                        .map(ResumeVersionResponse::from).toList());
    }

    @Transactional
    public ResumeResponse update(UUID userId, UUID resumeId, ResumeRequest request) {
        Resume resume = owned(userId, resumeId);
        checkVersion(resume, request.expectedVersion());
        entityManager.lock(resume, LockModeType.OPTIMISTIC);
        resume.rename(request.title().trim());
        resumes.flush();
        return ResumeResponse.from(resume);
    }

    @Transactional
    public ResumeResponse archive(UUID userId, UUID resumeId, boolean archive) {
        Resume resume = owned(userId, resumeId);
        if (archive) resume.archive(Instant.now()); else resume.restore();
        resumes.flush();
        return ResumeResponse.from(resume);
    }

    @Transactional
    public ResumeResponse selectVersion(UUID userId, UUID resumeId, SelectResumeVersionRequest request) {
        Resume resume = owned(userId, resumeId);
        var version = versions.findByIdAndResumeIdAndResumeUserId(request.versionId(), resumeId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Resume version not found."));
        checkVersion(resume, request.expectedVersion());
        entityManager.lock(resume, LockModeType.OPTIMISTIC);
        if (resume.getArchivedAt() != null) {
            throw new BusinessException("RESUME_ARCHIVED", "Archived resumes cannot select an active version.");
        }
        if (version.getStatus() != ResumeVersionStatus.READY) {
            throw new BusinessException("RESUME_VERSION_NOT_READY", "Only ready versions can be selected.");
        }
        resume.selectVersion(version.getId());
        resumes.flush();
        return ResumeResponse.from(resume);
    }

    private Resume owned(UUID userId, UUID id) {
        return resumes.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Resume not found."));
    }

    private static void checkVersion(Resume resume, Long expected) {
        if (expected == null || resume.getVersion() != expected) throw new OptimisticLockException("Version mismatch");
    }

    private static int number(String value, int fallback) {
        if (value == null) return fallback;
        try {
            if (!value.matches("[0-9]+")) throw invalidParameters();
            return Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            throw invalidParameters();
        }
    }

    private static BusinessException invalidParameters() {
        return new BusinessException("INVALID_QUERY_PARAMETER", "Invalid resume list parameter.");
    }
}
