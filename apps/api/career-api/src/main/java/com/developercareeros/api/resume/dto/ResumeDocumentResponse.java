package com.developercareeros.api.resume.dto;

import java.time.Instant;
import java.util.UUID;

public record ResumeDocumentResponse(
        UUID id,
        String status,
        String filename,
        String format,
        long sizeBytes,
        String sha256,
        Instant createdAt
) {
}

