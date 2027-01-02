package com.developercareeros.api.resume.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@ConfigurationProperties(prefix = "app.resume.storage", ignoreUnknownFields = false)
public record StorageProperties(
        @DefaultValue("false") boolean enabled,
        Provider provider,
        @DefaultValue("10485760") long maxFileSize,
        @DefaultValue({"PDF", "DOCX"}) List<DocumentFormat> allowedFormats,
        @DefaultValue("quarantine/") String quarantinePrefix,
        @DefaultValue("verified/") String verifiedPrefix,
        @DefaultValue("./storage") Path root,
        @DefaultValue("24h") Duration orphanGracePeriod,
        @DefaultValue("1h") Duration reconciliationDelay,
        @DefaultValue("false") boolean reconciliationEnabled,
        S3 s3,
        @DefaultValue Staging staging
) {
    public enum Provider { MEMORY, S3 }

    public static final long HARD_MAX_BYTES = 10485760L;
    public static final long MAX_STAGING_BYTES = 5368709120L;
    public static final int MAX_STAGING_OPERATIONS = 3;

    public StorageProperties(
            boolean enabled,
            Provider provider,
            long maxFileSize,
            List<DocumentFormat> allowedFormats,
            String quarantinePrefix,
            String verifiedPrefix,
            S3 s3,
            Staging staging
    ) {
        this(enabled, provider, maxFileSize, allowedFormats, quarantinePrefix, verifiedPrefix,
                Path.of("./storage"), Duration.ofHours(24), Duration.ofHours(1), false, s3, staging);
    }

    @ConstructorBinding
    public StorageProperties {
        if (maxFileSize < 1 || maxFileSize > HARD_MAX_BYTES
                || allowedFormats == null || allowedFormats.isEmpty()
                || allowedFormats.stream().anyMatch(Objects::isNull)
                || Set.copyOf(allowedFormats).size() != allowedFormats.size()
                || !validPrefix(quarantinePrefix) || !validPrefix(verifiedPrefix)
                || quarantinePrefix.startsWith(verifiedPrefix) || verifiedPrefix.startsWith(quarantinePrefix)) {
            throw new IllegalArgumentException("Invalid resume storage configuration.");
        }
        allowedFormats = List.copyOf(allowedFormats);
        if (root == null || orphanGracePeriod == null || orphanGracePeriod.isNegative()
                || reconciliationDelay == null || reconciliationDelay.isZero()
                || reconciliationDelay.isNegative()) {
            throw new IllegalArgumentException("Invalid resume storage location or reconciliation configuration.");
        }
        if (staging == null || staging.maxDiskBytes() < maxFileSize
                || staging.maxDiskBytes() > MAX_STAGING_BYTES
                || staging.maxConcurrentOperations() < 1
                || staging.maxConcurrentOperations() > MAX_STAGING_OPERATIONS) {
            throw new IllegalArgumentException("Invalid resume staging capacity.");
        }
        if (enabled && provider == null) {
            throw new IllegalArgumentException("Enabled storage requires a provider.");
        }
        if (enabled && provider == Provider.S3
                && (s3 == null || !validRegion(s3.region()) || !validBucket(s3.bucket()))) {
            throw new IllegalArgumentException("S3 storage requires a valid region and bucket.");
        }
    }

    public record S3(String region, String bucket) {}

    public record Staging(
            @DefaultValue("5368709120") long maxDiskBytes,
            @DefaultValue("3") int maxConcurrentOperations
    ) {}

    private static boolean validPrefix(String value) {
        return value != null && value.length() <= 200 && value.matches("[a-zA-Z0-9][a-zA-Z0-9/_-]*/")
                && !value.contains("//");
    }

    private static boolean validRegion(String value) {
        return value != null && value.length() <= 64 && value.matches("[a-z]{2}(-[a-z0-9]+)+-[0-9]+");
    }

    private static boolean validBucket(String value) {
        return value != null && value.length() >= 3 && value.length() <= 63
                && value.matches("[a-z0-9][a-z0-9.-]*[a-z0-9]")
                && !value.contains("..") && !value.matches("[0-9]+\\.[0-9]+\\.[0-9]+\\.[0-9]+")
                && !value.startsWith("xn--") && !value.startsWith("sthree-")
                && !value.startsWith("amzn-s3-demo-") && !value.endsWith("-s3alias")
                && !value.endsWith("--ol-s3") && !value.endsWith(".mrap")
                && !value.endsWith("--x-s3") && !value.endsWith("--table-s3");
    }
}
