package com.developercareeros.api.ai;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.developercareeros.api.ai.config.AiModelIdentity;
import com.developercareeros.api.ai.config.AiModelProperties;
import com.developercareeros.api.ai.resume.ResumeAnalysisVersions;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiWorkflowObservabilityTests {

    private static final Instant STARTED_AT = Instant.parse("2027-01-02T10:00:00Z");

    private SimpleMeterRegistry registry;
    private AiWorkflowObservability observability;
    private ListAppender<ILoggingEvent> logAppender;
    private Logger logger;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        observability = new AiWorkflowObservability(registry);
        logger = (Logger) LoggerFactory.getLogger(AiWorkflowObservability.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        logger.addAppender(logAppender);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(logAppender);
        registry.close();
    }

    @Test
    void recordsOneWorkflowAndEachExecutedStageWithBoundedMetricTags() {
        AiExecutionSummary summary = successfulSummary();

        observability.record(summary);

        assertEquals(1.0, registry.get("nextrole.ai.execution")
                .tag("provider", "ollama")
                .tag("outcome", "success")
                .counter()
                .count());
        assertEquals(1, registry.get("nextrole.ai.execution.duration")
                .tag("provider", "ollama")
                .tag("outcome", "success")
                .timer()
                .count());
        for (String stage : List.of("extraction", "evaluation", "feedback")) {
            assertEquals(1.0, registry.get("nextrole.ai.stage.execution")
                    .tag("provider", "ollama")
                    .tag("stage", stage)
                    .tag("outcome", "success")
                    .tag("failure_category", "none")
                    .counter()
                    .count());
            assertEquals(1, registry.get("nextrole.ai.stage.duration")
                    .tag("provider", "ollama")
                    .tag("stage", stage)
                    .tag("outcome", "success")
                    .timer()
                    .count());
        }
        assertMetricsHaveOnlyBoundedTags(summary.context().executionId().toString());
    }

    @Test
    void recordsFailureCategoryAndDoesNotCountSkippedStages() {
        AiExecutionSummary summary = failedSummary(
                AiFailureCategory.EVIDENCE_VALIDATION_ERROR,
                "evaluation",
                List.of(stage("extraction", AiExecutionOutcome.SUCCESS),
                        stage("evaluation", AiExecutionOutcome.FAILURE))
        );

        observability.record(summary);

        assertEquals(1.0, registry.get("nextrole.ai.execution")
                .tag("provider", "ollama")
                .tag("outcome", "failure")
                .counter()
                .count());
        assertEquals(1.0, registry.get("nextrole.ai.stage.execution")
                .tag("provider", "ollama")
                .tag("stage", "evaluation")
                .tag("outcome", "failure")
                .tag("failure_category", "evidence_validation_error")
                .counter()
                .count());
        assertEquals(1, registry.get("nextrole.ai.stage.duration")
                .tag("provider", "ollama")
                .tag("stage", "evaluation")
                .tag("outcome", "failure")
                .timer()
                .count());
        assertEquals(0, registry.find("nextrole.ai.stage.execution").tag("stage", "feedback").meters().size());
    }

    @Test
    void concurrentExecutionsKeepFailureMetadataSeparateAndNeverTagIdentifiers() throws Exception {
        AiExecutionSummary providerFailure = failedSummary(
                AiFailureCategory.PROVIDER_UNAVAILABLE,
                "extraction",
                List.of(stage("extraction", AiExecutionOutcome.FAILURE))
        );
        AiExecutionSummary validationFailure = failedSummary(
                AiFailureCategory.OUTPUT_VALIDATION_ERROR,
                "feedback",
                List.of(stage("extraction", AiExecutionOutcome.SUCCESS),
                        stage("evaluation", AiExecutionOutcome.SUCCESS),
                        stage("feedback", AiExecutionOutcome.FAILURE))
        );

        CompletableFuture<Void> first = CompletableFuture.runAsync(() -> observability.record(providerFailure));
        CompletableFuture<Void> second = CompletableFuture.runAsync(() -> observability.record(validationFailure));
        CompletableFuture.allOf(first, second).get();

        assertEquals(2.0, registry.get("nextrole.ai.execution")
                .tag("provider", "ollama")
                .tag("outcome", "failure")
                .counter()
                .count());
        assertEquals(1.0, registry.get("nextrole.ai.stage.execution")
                .tag("provider", "ollama")
                .tag("stage", "extraction")
                .tag("outcome", "failure")
                .tag("failure_category", "provider_unavailable")
                .counter()
                .count());
        assertEquals(1.0, registry.get("nextrole.ai.stage.execution")
                .tag("provider", "ollama")
                .tag("stage", "feedback")
                .tag("outcome", "failure")
                .tag("failure_category", "output_validation_error")
                .counter()
                .count());
        assertMetricsHaveOnlyBoundedTags(
                providerFailure.context().executionId().toString(),
                validationFailure.context().executionId().toString()
        );
    }

    @Test
    void lifecycleLogsContainSafeIdentifiersButNotResumeOrEvidenceContent() {
        String privateResumeContent = "PRIVATE_RESUME_CONTENT";
        String privateEvidenceQuote = "PRIVATE_EVIDENCE_QUOTE";
        AiExecutionSummary summary = failedSummary(
                AiFailureCategory.EVIDENCE_VALIDATION_ERROR,
                "evaluation",
                List.of(stage("evaluation", AiExecutionOutcome.FAILURE))
        );

        observability.executionStarted(summary.context());
        observability.record(summary);

        String logs = logAppender.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .reduce("", (all, line) -> all + line + "\n");
        assertTrue(logs.contains(summary.context().executionId().toString()));
        assertTrue(logs.contains("evidence_validation_error"));
        assertFalse(logs.contains(privateResumeContent));
        assertFalse(logs.contains(privateEvidenceQuote));
        assertFalse(logs.contains("resumeDocumentId"));
        assertFalse(logs.contains("userId"));
    }

    private void assertMetricsHaveOnlyBoundedTags(String... executionIds) {
        Set<String> allowedKeys = Set.of("provider", "outcome", "stage", "failure_category");
        Set<String> allowedValues = Set.of(
                "ollama", "success", "failure", "extraction", "evaluation", "feedback", "other",
                "none", "provider_unavailable", "provider_timeout", "provider_error",
                "structured_output_error", "output_validation_error", "evidence_validation_error",
                "workflow_error"
        );
        for (Meter meter : registry.getMeters()) {
            for (var tag : meter.getId().getTags()) {
                assertTrue(allowedKeys.contains(tag.getKey()));
                assertTrue(allowedValues.contains(tag.getValue()));
                for (String executionId : executionIds) {
                    assertFalse(tag.getValue().contains(executionId));
                }
            }
        }
    }

    private static AiExecutionSummary successfulSummary() {
        AiExecutionContext context = context();
        List<AiStageExecution> stages = List.of(
                stage("extraction", AiExecutionOutcome.SUCCESS),
                stage("evaluation", AiExecutionOutcome.SUCCESS),
                stage("feedback", AiExecutionOutcome.SUCCESS)
        );
        return AiExecutionSummary.completed(
                context,
                stages,
                STARTED_AT.plusMillis(100),
                AiExecutionOutcome.SUCCESS,
                null
        );
    }

    private static AiExecutionSummary failedSummary(
            AiFailureCategory category,
            String failedStage,
            List<AiStageExecution> stages
    ) {
        AiExecutionContext context = context();
        return AiExecutionSummary.completed(
                context,
                stages,
                STARTED_AT.plusMillis(100),
                AiExecutionOutcome.FAILURE,
                AiFailure.create(category, failedStage)
        );
    }

    private static AiExecutionContext context() {
        AiModelIdentity identity = new AiModelIdentity(
                AiModelProperties.Provider.OLLAMA,
                "test-model",
                URI.create("http://localhost:11434"),
                null,
                null
        );
        return new AiExecutionContext(
                UUID.randomUUID(),
                AiModelProperties.Provider.OLLAMA,
                identity,
                ResumeAnalysisVersions.WORKFLOW_VERSION,
                STARTED_AT
        );
    }

    private static AiStageExecution stage(String name, AiExecutionOutcome outcome) {
        Instant stageStart = STARTED_AT.plusMillis(5);
        return AiStageExecution.completed(
                name,
                switch (name) {
                    case "extraction" -> ResumeAnalysisVersions.EXTRACTION_PROMPT_VERSION;
                    case "evaluation" -> ResumeAnalysisVersions.EVALUATION_PROMPT_VERSION;
                    default -> ResumeAnalysisVersions.FEEDBACK_PROMPT_VERSION;
                },
                stageStart,
                stageStart.plusMillis(10),
                outcome
        );
    }
}
