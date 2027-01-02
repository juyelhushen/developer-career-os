package com.developercareeros.api.resume.storage.persistence;

import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

public record StorageSourceIdentity(
        StorageProvider provider,
        UUID providerNamespaceId,
        String bucket,
        String key,
        String versionId
) {
    public StorageSourceIdentity {
        if (provider == null || providerNamespaceId == null
                || !validText(bucket, 255, 255)
                || !validText(key, 1024, 1024)
                || !validVersion(versionId)) {
            throw new IllegalArgumentException("Invalid storage source identity.");
        }
    }

    @Override
    public String toString() {
        return "StorageSourceIdentity[redacted]";
    }

    private static boolean validVersion(String value) {
        return validText(value, 1024, 1024) && !value.strip().equalsIgnoreCase("null");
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
