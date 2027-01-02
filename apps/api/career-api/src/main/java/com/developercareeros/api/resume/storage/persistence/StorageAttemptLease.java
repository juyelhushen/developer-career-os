package com.developercareeros.api.resume.storage.persistence;

import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

public record StorageAttemptLease(
        UUID operationId,
        UUID attemptId,
        long generation,
        UUID leaseToken,
        Instant leaseUntil,
        short providerCode,
        UUID providerNamespaceId,
        String destinationBucket,
        String destinationKey
) {
    public StorageAttemptLease {
        if (operationId == null || attemptId == null || generation < 0 || leaseToken == null
                || leaseUntil == null || providerCode < 1 || providerNamespaceId == null
                || !validText(destinationBucket, 255, 255)
                || !validText(destinationKey, 1024, 1024)) {
            throw new IllegalArgumentException("Invalid storage attempt lease.");
        }
    }

    @Override
    public String toString() {
        return "StorageAttemptLease[redacted]";
    }

    private static boolean validText(String value, int maxLength, int maxUtf8Bytes) {
        if (value == null || value.isBlank() || value.length() > maxLength
                || value.codePoints().anyMatch(Character::isISOControl)) {
            return false;
        }
        try {
            return StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(value)).remaining() <= maxUtf8Bytes;
        } catch (java.nio.charset.CharacterCodingException ex) {
            return false;
        }
    }
}
