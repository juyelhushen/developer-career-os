package com.developercareeros.api.resume.dto;

import com.developercareeros.api.resume.domain.ResumeVersion;
import com.developercareeros.api.resume.domain.ResumeVersionOrigin;
import com.developercareeros.api.resume.domain.ResumeVersionStatus;
import java.time.Instant;
import java.util.UUID;

public record ResumeVersionResponse(UUID id, int versionNumber, ResumeVersionOrigin origin,
        String originalFilename, String contentType, Long fileSizeBytes, String sha256Checksum,
        ResumeVersionStatus status, Instant createdAt) {
    public static ResumeVersionResponse from(ResumeVersion value) {
        return new ResumeVersionResponse(value.getId(), value.getVersionNumber(), value.getOrigin(),
                value.getOriginalFilename(), value.getContentType(), value.getFileSizeBytes(),
                value.getSha256Checksum(), value.getStatus(), value.getCreatedAt());
    }
}
