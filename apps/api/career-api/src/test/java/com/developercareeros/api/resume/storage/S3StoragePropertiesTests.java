package com.developercareeros.api.resume.storage;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.FieldError;

import static org.assertj.core.api.Assertions.assertThat;

class S3StoragePropertiesTests {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(PropertiesTestConfiguration.class)
            .withPropertyValues(
                    "nextrole.storage.s3.enabled=true",
                    "nextrole.storage.s3.region=ap-south-1",
                    "nextrole.storage.s3.bucket=test-private-bucket",
                    "nextrole.storage.s3.quarantine-prefix=quarantine/",
                    "nextrole.storage.s3.verified-prefix=verified/");

    @Test
    void bindsValidConfiguration() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            S3StorageProperties properties = context.getBean(S3StorageProperties.class);
            assertThat(properties.enabled()).isTrue();
            assertThat(properties.region()).isEqualTo("ap-south-1");
            assertThat(properties.bucket()).isEqualTo("test-private-bucket");
            assertThat(properties.quarantinePrefix()).isEqualTo("quarantine/");
            assertThat(properties.verifiedPrefix()).isEqualTo("verified/");
        });
    }

    @Test
    void rejectsBlankRegionBucketAndPrefixesWithFieldErrors() {
        assertInvalidField("region", "region");
        assertInvalidField("bucket", "bucket");
        assertInvalidField("quarantine-prefix", "quarantinePrefix");
        assertInvalidField("verified-prefix", "verifiedPrefix");
        assertInvalidFieldValue("region", "   ", "region");
        assertInvalidFieldValue("bucket", "   ", "bucket");
    }

    @Test
    void rejectsPrefixesWithoutTrailingSlash() {
        assertInvalidFieldValue("quarantine-prefix", "quarantine", "quarantinePrefix");
        assertInvalidFieldValue("verified-prefix", "verified", "verifiedPrefix");
    }

    @Test
    void rejectsIdenticalPrefixesWhenEnabled() {
        runner.withPropertyValues("nextrole.storage.s3.verified-prefix=quarantine/")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasRootCauseMessage("Quarantine and verified prefixes must be different");
                });
    }

    @Test
    void identicalPrefixesAreNotRejectedWhenDisabledAndPropertiesAreBound() {
        runner.withPropertyValues("nextrole.storage.s3.enabled=false",
                        "nextrole.storage.s3.verified-prefix=quarantine/")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(S3StorageProperties.class).enabled()).isFalse();
                });
    }

    @Test
    void fieldValidationStillAppliesWhenDisabledPropertiesAreExplicitlyBound() {
        runner.withPropertyValues("nextrole.storage.s3.enabled=false", "nextrole.storage.s3.region=")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasStackTraceContaining("region")
                            .hasStackTraceContaining("must not be blank");
                });
    }

    private void assertInvalidField(String property, String field) {
        assertInvalidFieldValue(property, "", field);
    }

    private void assertInvalidFieldValue(String property, String value, String field) {
        runner.withPropertyValues("nextrole.storage.s3." + property + "=" + value).run(context -> {
            assertThat(context).hasFailed();
            Throwable cause = context.getStartupFailure();
            while (cause != null && !(cause instanceof BindValidationException)) cause = cause.getCause();
            assertThat(cause).as("validation error for %s", property).isInstanceOf(BindValidationException.class);
            BindValidationException validation = (BindValidationException) cause;
            assertThat(validation.getValidationErrors().getAllErrors())
                    .filteredOn(error -> error instanceof FieldError)
                    .extracting(error -> ((FieldError) error).getField())
                    .contains(field);
        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(S3StorageProperties.class)
    static class PropertiesTestConfiguration {
    }
}
