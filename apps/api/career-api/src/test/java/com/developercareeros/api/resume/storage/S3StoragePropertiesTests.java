package com.developercareeros.api.resume.storage;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.nio.file.Path;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class S3StoragePropertiesTests {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(StorageConfiguration.class)
            .withPropertyValues("app.resume.storage.enabled=true", "app.resume.storage.provider=s3",
                    "app.resume.storage.s3.region=ap-south-1", "app.resume.storage.s3.bucket=test-private-bucket");

    @Test
    void bindsValidPropertiesAndCapacityDefaults() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            StorageProperties properties = context.getBean(StorageProperties.class);
            assertThat(properties.provider()).isEqualTo(StorageProperties.Provider.S3);
            assertThat(properties.s3().region()).isEqualTo("ap-south-1");
            assertThat(properties.s3().bucket()).isEqualTo("test-private-bucket");
            assertThat(properties.maxFileSize()).isEqualTo(10485760);
            assertThat(properties.staging().maxDiskBytes()).isEqualTo(5368709120L);
            assertThat(properties.staging().maxConcurrentOperations()).isEqualTo(3);
        });
    }

    @Test
    void rejectsInvalidSizesFormatsPrefixesAndCapacity() {
        for (String property : new String[]{
                "max-file-size=0", "max-file-size=10485761",
                "allowed-formats=", "allowed-formats=EXE", "allowed-formats=PDF,PDF",
                "quarantine-prefix=", "verified-prefix=", "quarantine-prefix=quarantine",
                "verified-prefix=verified", "quarantine-prefix=../unsafe/",
                "quarantine-prefix=verified/", "quarantine-prefix=verified/sub/",
                "verified-prefix=quarantine/", "verified-prefix=quarantine/sub/",
                "staging.max-disk-bytes=0", "staging.max-disk-bytes=10485759",
                "staging.max-disk-bytes=5368709121", "staging.max-concurrent-operations=4",
                "staging.max-concurrent-operations=0", "staging.max-concurrent-operations=-1"
        }) {
            runner.withPropertyValues("app.resume.storage." + property)
                    .run(context -> assertThat(context).as(property).hasFailed());
        }
    }

    @Test
    void rejectsInvalidRegionAndBucket() {
        for (String property : new String[]{
                "s3.region=", "s3.region= ", "s3.region=AP-SOUTH-1", "s3.region=not-a-region",
                "s3.bucket=", "s3.bucket= ", "s3.bucket=ab", "s3.bucket=Bad_Bucket",
                "s3.bucket=192.168.1.1", "s3.bucket=bad..bucket", "s3.bucket=test--x-s3"
        }) {
            runner.withPropertyValues("app.resume.storage." + property)
                    .run(context -> assertThat(context).as(property).hasFailed());
        }
    }

    @Test
    void supportsValidDistinctPrefixesAndCustomStagingSettings() {
        runner.withPropertyValues("app.resume.storage.quarantine-prefix=uploads/quarantine/",
                        "app.resume.storage.verified-prefix=uploads/verified/",
                        "app.resume.storage.staging.max-disk-bytes=20971520",
                        "app.resume.storage.staging.max-concurrent-operations=2")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(StorageProperties.class).staging().maxDiskBytes()).isEqualTo(20971520);
                });
    }

    @Test
    void bindsLocalStorageAndReconciliationSettings() {
        runner.withPropertyValues(
                        "app.resume.storage.root=target/resume-files",
                        "app.resume.storage.orphan-grace-period=12h",
                        "app.resume.storage.reconciliation-delay=30m",
                        "app.resume.storage.reconciliation-enabled=true")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    StorageProperties properties = context.getBean(StorageProperties.class);
                    assertThat(properties.root()).isEqualTo(Path.of("target/resume-files"));
                    assertThat(properties.orphanGracePeriod()).isEqualTo(Duration.ofHours(12));
                    assertThat(properties.reconciliationDelay()).isEqualTo(Duration.ofMinutes(30));
                    assertThat(properties.reconciliationEnabled()).isTrue();
                });
    }
}
