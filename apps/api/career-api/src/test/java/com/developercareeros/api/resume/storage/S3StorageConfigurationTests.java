package com.developercareeros.api.resume.storage;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import static org.assertj.core.api.Assertions.assertThat;

class S3StorageConfigurationTests {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(S3StorageConfiguration.class);

    @Test
    void disabledOrMissingFlagDoesNotCreateClientOrBindProperties() {
        runner.run(context -> {
            assertThat(context).hasNotFailed().doesNotHaveBean(S3Client.class)
                    .doesNotHaveBean(S3StorageProperties.class);
        });
        runner.withPropertyValues("nextrole.storage.s3.enabled=false")
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(S3Client.class)
                        .doesNotHaveBean(S3StorageProperties.class));
    }

    @Test
    void enabledConfigurationCreatesClientWithConfiguredRegionAndDefaultCredentialsChain() {
        configuredRunner().run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(S3Client.class);
            S3Client client = context.getBean(S3Client.class);
            assertThat(client.serviceClientConfiguration().region()).isEqualTo(Region.AP_SOUTH_1);
            assertThat(client.serviceClientConfiguration().credentialsProvider())
                    .isInstanceOf(DefaultCredentialsProvider.class);
        });
        configuredRunner().withPropertyValues("nextrole.storage.s3.region=us-west-2")
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(S3Client.class);
                    assertThat(context.getBean(S3Client.class).serviceClientConfiguration().region())
                            .isEqualTo(Region.US_WEST_2);
                });
    }

    @Test
    void enabledInvalidConfigurationFailsBeforeClientCreation() {
        configuredRunner().withPropertyValues("nextrole.storage.s3.bucket=")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasStackTraceContaining("bucket")
                            .hasStackTraceContaining("must not be blank");
                });
        configuredRunner().withPropertyValues("nextrole.storage.s3.verified-prefix=quarantine/")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasRootCauseMessage("Quarantine and verified prefixes must be different");
                });
    }

    private ApplicationContextRunner configuredRunner() {
        return runner.withPropertyValues(
                "nextrole.storage.s3.enabled=true",
                "nextrole.storage.s3.region=ap-south-1",
                "nextrole.storage.s3.bucket=test-private-bucket",
                "nextrole.storage.s3.quarantine-prefix=quarantine/",
                "nextrole.storage.s3.verified-prefix=verified/");
    }
}
