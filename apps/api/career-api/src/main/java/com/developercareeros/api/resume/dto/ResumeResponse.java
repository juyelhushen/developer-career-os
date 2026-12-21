package com.developercareeros.api.resume.dto;

import com.developercareeros.api.resume.domain.Resume;
import java.time.Instant;
import java.util.UUID;

public record ResumeResponse(UUID id, String title, UUID activeVersionId, long version,
                             Instant createdAt, Instant updatedAt, Instant archivedAt) {
    public static ResumeResponse from(Resume resume) {
        return new ResumeResponse(resume.getId(), resume.getTitle(), resume.getActiveVersionId(),
                resume.getVersion(), resume.getCreatedAt(), resume.getUpdatedAt(), resume.getArchivedAt());
    }
}
