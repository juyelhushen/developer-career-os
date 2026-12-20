package com.developercareeros.api.identity;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.developercareeros.api.identity.config.IdentityProperties;
import com.developercareeros.api.identity.config.ResendProperties;
import com.developercareeros.api.identity.service.AfterCommitExecutor;
import com.developercareeros.api.identity.service.impl.ResendEmailSender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.RestClient;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class EmailLoggingTests {
    @Test
    void afterCommitFailureLogsUnknownCategoryAndExceptionType() {
        Logger logger = (Logger) LoggerFactory.getLogger(AfterCommitExecutor.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        TransactionSynchronizationManager.initSynchronization();
        try {
            new AfterCommitExecutor().execute(() -> {
                throw new IllegalStateException("test-key example-token");
            });
            for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
                synchronization.afterCommit();
            }
            assertThat(appender.list).hasSize(1);
            assertThat(appender.list.getFirst().getFormattedMessage())
                    .contains("delivery failed", "UNKNOWN_FAILURE", "IllegalStateException")
                    .doesNotContain("test-key", "example-token", "HTTP status");
            assertThat(appender.list.getFirst().getThrowableProxy()).isNull();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test
    void providerFailureLogContainsOnlySafeMetadata() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.resend.com");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.resend.com/emails"))
            .andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
                    .body("{\"name\":\"validation_error\",\"message\":\"test-key example-token recipient@example.test https://app.example.test/verify-email?token=example-token\"}"));
        ResendEmailSender sender = new ResendEmailSender(
            new ResendProperties("test-key", "sender@example.test", "https://app.example.test"),
            new IdentityProperties(Duration.ofHours(24), Duration.ofMinutes(30), Duration.ofDays(30),
                    5, Duration.ofMinutes(15), null, null), builder.build());
        Logger logger = (Logger) LoggerFactory.getLogger(AfterCommitExecutor.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        TransactionSynchronizationManager.initSynchronization();
        try {
        new AfterCommitExecutor().execute(() -> sender.sendVerificationEmail("recipient@example.test", "example-token"));
        for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
            synchronization.afterCommit();
        }
        assertThat(appender.list).hasSize(1);
        assertThat(appender.list.getFirst().getFormattedMessage())
                .contains("PROVIDER_REJECTED", "HTTP status: 403", "ResendEmailSender$EmailDeliveryException")
                .doesNotContain("test-key", "sender@example.test", "recipient@example.test", "example-token",
                        "https://app.example.test", "validation_error", "message");
        assertThat(appender.list.getFirst().getThrowableProxy()).isNull();
        server.verify();
        } finally {
        TransactionSynchronizationManager.clearSynchronization();
        logger.detachAppender(appender);
        appender.stop();
        }
    }
}
