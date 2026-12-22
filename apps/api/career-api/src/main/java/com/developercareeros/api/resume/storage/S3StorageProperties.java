package com.developercareeros.api.resume.storage;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "nextrole.storage.s3")
public record S3StorageProperties(
        boolean enabled,

        @NotBlank
        String region,

        @NotBlank
        String bucket,

        @NotBlank
        @Pattern(regexp = ".+/$", message = "Quarantine prefix must end with /")
        String quarantinePrefix,

        @NotBlank
        @Pattern(regexp = ".+/$", message = "Verified prefix must end with /")
        String verifiedPrefix
) {

        public S3StorageProperties {
                if (enabled
                        && quarantinePrefix != null
                        && quarantinePrefix.equals(verifiedPrefix)) {
                        throw new IllegalArgumentException(
                                "Quarantine and verified prefixes must be different"
                        );
                }
        }
}