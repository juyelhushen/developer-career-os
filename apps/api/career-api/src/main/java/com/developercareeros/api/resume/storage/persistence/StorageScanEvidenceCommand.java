package com.developercareeros.api.resume.storage.persistence;

import com.developercareeros.api.resume.storage.DocumentFormat;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.UUID;

public record StorageScanEvidenceCommand(
        StorageAttemptLease attempt,
        String objectVersionId,
        String verifiedChecksum,
        DocumentFormat documentFormat,
        String policyId,
        String policyVersion,
        StorageScanOutcome outcome,
        UUID scanRequestId
) {
    public StorageScanEvidenceCommand {
        Objects.requireNonNull(attempt, "attempt");
        Objects.requireNonNull(documentFormat, "documentFormat");
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(scanRequestId, "scanRequestId");
        new StorageSourceIdentity(StorageProvider.S3, attempt.providerNamespaceId(),
                attempt.destinationBucket(), attempt.destinationKey(), objectVersionId);
        if (attempt.providerCode() != StorageProvider.S3.protocolCode()
                || attempt.destinationKey().getBytes(StandardCharsets.UTF_8).length > 512
                || verifiedChecksum == null || !verifiedChecksum.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Invalid scan object identity or checksum.");
        }
        validateText(policyId, 128, "policy ID");
        validateText(policyVersion, 64, "policy version");
    }

    @Override
    public String toString() {
        return "StorageScanEvidenceCommand[attempt=" + attempt + ", outcome=" + outcome
                + ", scanRequestId=" + scanRequestId + "]";
    }

    private static void validateText(String value, int maxLength, String field) {
        if (value == null || value.isBlank() || value.length() > maxLength
                || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Invalid scan " + field + ".");
        }
        try {
            StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(value));
        } catch (java.nio.charset.CharacterCodingException ex) {
            throw new IllegalArgumentException("Invalid UTF-8 scan " + field + ".", ex);
        }
    }
}
