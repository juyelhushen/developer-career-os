package com.developercareeros.api.resume.dto;

import java.time.Instant;
import java.util.UUID;

public record ResumeExtractionResponse(
        UUID id,
        UUID resumeDocumentId,
        String status,
        int schemaVersion,
        String sourceSha256,
        long sourceSizeBytes,
        int attempts,
        boolean confirmed,
        Instant confirmedAt,
        Instant lastAttemptAt,
        String failureCode,
        String failureMessage,
        Instant createdAt,
        Instant updatedAt
) {}
