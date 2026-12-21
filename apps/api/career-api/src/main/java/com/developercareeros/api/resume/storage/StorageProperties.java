package com.developercareeros.api.resume.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@ConfigurationProperties(prefix = "app.resume.storage")
public record StorageProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("NONE") Provider provider,
        @DefaultValue("10485760") long maxFileSize,
        @DefaultValue({"PDF", "DOCX"}) List<DocumentFormat> allowedFormats,
        @DefaultValue("quarantine/") String quarantinePrefix,
        @DefaultValue("verified/") String verifiedPrefix,
        String region
) {
    public enum Provider { NONE, MEMORY, S3 }
    public static final long HARD_MAX_BYTES = 10485760L;

    public StorageProperties {
        if (provider == null || maxFileSize < 1 || maxFileSize > HARD_MAX_BYTES
                || allowedFormats == null || allowedFormats.isEmpty()
                || allowedFormats.stream().anyMatch(Objects::isNull) || Set.copyOf(allowedFormats).size() != allowedFormats.size()
                || !validPrefix(quarantinePrefix) || !validPrefix(verifiedPrefix)
                || quarantinePrefix.startsWith(verifiedPrefix) || verifiedPrefix.startsWith(quarantinePrefix)) {
            throw new IllegalArgumentException("Invalid resume storage configuration.");
        }
        allowedFormats = List.copyOf(allowedFormats);
        if (enabled && provider == Provider.NONE) throw new IllegalArgumentException("Enabled storage requires a provider.");
        if (enabled && provider == Provider.S3 && (region == null || region.isBlank())) {
            throw new IllegalArgumentException("S3 storage requires a region.");
        }
    }

    private static boolean validPrefix(String value) {
        return value != null && value.length() <= 200 && value.matches("[a-zA-Z0-9][a-zA-Z0-9/_-]*/")
                && !value.contains("//");
    }
}
