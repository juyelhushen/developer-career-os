package com.developercareeros.api.resume.storage.persistence;

import java.time.Instant;
import java.util.UUID;

public record StorageScanEvidenceResult(
        UUID evidenceId,
        long scanRevision,
        UUID scannerId,
        StorageScanOutcome outcome,
        Instant scannedAt
) {
    public StorageScanEvidenceResult {
        if (evidenceId == null || scanRevision < 1 || scannerId == null
                || outcome == null || scannedAt == null) {
            throw new IllegalArgumentException("Invalid scan evidence result.");
        }
    }
}
