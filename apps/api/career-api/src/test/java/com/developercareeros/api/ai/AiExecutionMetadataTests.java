package com.developercareeros.api.ai;

import com.developercareeros.api.ai.config.AiModelIdentity;
import com.developercareeros.api.ai.config.AiModelProperties;
import com.developercareeros.api.ai.resume.ResumeAnalysisVersions;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AiExecutionMetadataTests {

    private static final Instant STARTED_AT = Instant.parse("2026-03-01T10:00:00Z");

    @Test
    void createsUniqueContextsWithConfiguredIdentitySnapshotAndWorkflowVersion() {
        AiModelProperties properties = modelProperties("llama3.2:instruct");

        AiExecutionContext first = AiExecutionContext.create(properties, STARTED_AT);
        AiExecutionContext second = AiExecutionContext.create(properties, STARTED_AT);

        assertNotEquals(first.executionId(), second.executionId());
        assertEquals(AiModelProperties.Provider.OLLAMA, first.provider());
        assertEquals(properties.identity(), first.modelIdentity());
        assertEquals("llama3.2:instruct", first.modelIdentity().configuredModelTag());
        assertEquals(ResumeAnalysisVersions.WORKFLOW_VERSION, first.workflowVersion());
        assertEquals(STARTED_AT, first.startedAt());
    }

    @Test
    void calculatesStageAndWorkflowDurationsAndPreservesOutcomes() {
        Instant stageStart = STARTED_AT.plusMillis(100);
        Instant stageEnd = stageStart.plusMillis(37);
        AiStageExecution stage = AiStageExecution.completed(
                "evaluation",
                ResumeAnalysisVersions.EVALUATION_PROMPT_VERSION,
                stageStart,
                stageEnd,
                AiExecutionOutcome.FAILURE
        );
        AiExecutionContext context = AiExecutionContext.create(modelProperties("llama3.2"), STARTED_AT);

        AiExecutionSummary summary = AiExecutionSummary.completed(
                context,
                List.of(stage),
                STARTED_AT.plusMillis(200),
                AiExecutionOutcome.FAILURE,
                AiFailure.create(AiFailureCategory.WORKFLOW_ERROR, "evaluation")
        );

        assertEquals(37, stage.durationMillis());
        assertEquals(AiExecutionOutcome.FAILURE, stage.outcome());
        assertEquals(200, summary.durationMillis());
        assertEquals(AiExecutionOutcome.FAILURE, summary.outcome());
        assertEquals(
                AiFailureCategory.WORKFLOW_ERROR,
                summary.classifiedFailure().orElseThrow().category()
        );
        assertEquals(List.of(stage), summary.stages());
        assertThrows(UnsupportedOperationException.class, () -> summary.stages().add(stage));
    }

    @Test
    void rejectsInvalidStageTiming() {
        assertThrows(
                IllegalArgumentException.class,
                () -> AiStageExecution.completed(
                        "extraction",
                        ResumeAnalysisVersions.EXTRACTION_PROMPT_VERSION,
                        STARTED_AT.plusSeconds(1),
                        STARTED_AT,
                        AiExecutionOutcome.SUCCESS
                )
        );
    }

    private static AiModelProperties modelProperties(String model) {
        return new AiModelProperties(
                AiModelProperties.Provider.OLLAMA,
                model,
                "http://localhost:11434",
                new AiModelProperties.Generation(0.0, null),
                null,
                null
        );
    }
}
