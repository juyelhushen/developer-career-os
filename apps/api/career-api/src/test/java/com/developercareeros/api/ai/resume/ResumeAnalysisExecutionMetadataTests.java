package com.developercareeros.api.ai.resume;

import com.developercareeros.api.ai.AiFailureCategory;
import com.developercareeros.api.ai.AiFailureException;
import com.developercareeros.api.ai.AiExecutionOutcome;
import com.developercareeros.api.ai.config.AiModelProperties;
import com.developercareeros.api.ai.resume.nodes.ResumeEvaluationNode;
import com.developercareeros.api.ai.resume.nodes.ResumeExtractionNode;
import com.developercareeros.api.ai.resume.nodes.ResumeFeedbackNode;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.RunnableConfig;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;

import java.net.SocketTimeoutException;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ResumeAnalysisExecutionMetadataTests {

    @Test
    void preservesFailedStageMetadataAndKeepsItSeparateFromAnalysisResults() throws Exception {
        ResumeExtractionNode extractionNode = mock(ResumeExtractionNode.class);
        ResumeEvaluationNode evaluationNode = mock(ResumeEvaluationNode.class);
        ResumeFeedbackNode feedbackNode = mock(ResumeFeedbackNode.class);
        when(extractionNode.execute(any())).thenThrow(
                AiFailureException.outputValidation(new IllegalArgumentException("private diagnostic"))
        );

        CompiledGraph<ResumeAnalysisState> graph = new ResumeAnalysisGraph(
                extractionNode,
                evaluationNode,
                feedbackNode,
                modelProperties()
        ).resumeAnalysisWorkflowGraph();

        var result = graph.invokeSync(
                GraphInput.args(Map.of(ResumeAnalysisState.RESUME_TEXT, "resume data")),
                RunnableConfig.empty()
        );
        ResumeAnalysisState state = result.asState();

        assertEquals(ResumeAnalysisState.Status.FAILED, state.analysisStatus().orElseThrow());
        assertNotNull(state.executionContext().orElseThrow());
        assertEquals(1, state.stageExecutions().size());
        assertEquals("extraction", state.stageExecutions().getFirst().stageName());
        assertEquals(
                ResumeAnalysisVersions.EXTRACTION_PROMPT_VERSION,
                state.stageExecutions().getFirst().promptVersion()
        );
        assertEquals(AiExecutionOutcome.FAILURE, state.stageExecutions().getFirst().outcome());
        assertEquals(AiFailureCategory.OUTPUT_VALIDATION_ERROR, state.executionFailure().orElseThrow().category());
        assertEquals("extraction", state.executionFailure().orElseThrow().stageName());
        assertNotNull(state.executionSummary().orElseThrow());
        assertEquals(AiExecutionOutcome.FAILURE, state.executionSummary().orElseThrow().outcome());
        assertEquals(state.executionContext().orElseThrow(), state.executionSummary().orElseThrow().context());
        assertEquals(
                state.executionFailure().orElseThrow(),
                state.executionSummary().orElseThrow().classifiedFailure().orElseThrow()
        );
        assertFalse(state.executionSummary().orElseThrow().stages().isEmpty());
        assertFalse(state.extractedInformation().isPresent());
        assertFalse(state.evaluation().isPresent());
        assertFalse(state.feedback().isPresent());
        verifyNoInteractions(evaluationNode, feedbackNode);
    }

    @Test
    void recordsSuccessForEveryExecutedStage() throws Exception {
        ResumeExtractionNode extractionNode = mock(ResumeExtractionNode.class);
        ResumeEvaluationNode evaluationNode = mock(ResumeEvaluationNode.class);
        ResumeFeedbackNode feedbackNode = mock(ResumeFeedbackNode.class);
        when(extractionNode.execute(any())).thenReturn(
                Map.of(ResumeAnalysisState.EXTRACTED_INFORMATION, "extracted")
        );
        when(evaluationNode.execute(any())).thenReturn(
                Map.of(ResumeAnalysisState.EVALUATION, "evaluated")
        );
        when(feedbackNode.execute(any())).thenReturn(
                Map.of(ResumeAnalysisState.FEEDBACK, "feedback")
        );

        CompiledGraph<ResumeAnalysisState> graph = new ResumeAnalysisGraph(
                extractionNode,
                evaluationNode,
                feedbackNode,
                modelProperties()
        ).resumeAnalysisWorkflowGraph();
        ResumeAnalysisState state = invoke(graph);

        assertEquals(ResumeAnalysisState.Status.COMPLETED, state.analysisStatus().orElseThrow());
        assertEquals(3, state.stageExecutions().size());
        assertEquals(
                java.util.List.of("extraction", "evaluation", "feedback"),
                state.stageExecutions().stream().map(stage -> stage.stageName()).toList()
        );
        assertTrue(state.stageExecutions().stream()
                .allMatch(stage -> stage.outcome() == AiExecutionOutcome.SUCCESS));
        assertEquals(AiExecutionOutcome.SUCCESS, state.executionSummary().orElseThrow().outcome());
        assertEquals(state.executionContext().orElseThrow(), state.executionSummary().orElseThrow().context());
        assertTrue(state.executionSummary().orElseThrow().completedAt()
                .isAfter(state.executionContext().orElseThrow().startedAt())
                || state.executionSummary().orElseThrow().completedAt()
                .equals(state.executionContext().orElseThrow().startedAt()));
    }

    @Test
    void graphInvocationsReceiveIsolatedExecutionIds() throws Exception {
        ResumeExtractionNode extractionNode = mock(ResumeExtractionNode.class);
        ResumeEvaluationNode evaluationNode = mock(ResumeEvaluationNode.class);
        ResumeFeedbackNode feedbackNode = mock(ResumeFeedbackNode.class);
        when(extractionNode.execute(any())).thenThrow(
                AiFailureException.outputValidation(new IllegalArgumentException("stop"))
        );

        CompiledGraph<ResumeAnalysisState> graph = new ResumeAnalysisGraph(
                extractionNode,
                evaluationNode,
                feedbackNode,
                modelProperties()
        ).resumeAnalysisWorkflowGraph();

        ResumeAnalysisState first = invoke(graph);
        ResumeAnalysisState second = invoke(graph);

        assertNotEquals(
                first.executionContext().orElseThrow().executionId(),
                second.executionContext().orElseThrow().executionId()
        );
        assertNotEquals(
                first.executionSummary().orElseThrow().context().executionId(),
                second.executionSummary().orElseThrow().context().executionId()
        );
    }

    @Test
    void concurrentFailuresKeepExecutionMetadataIsolated() throws Exception {
        ResumeExtractionNode extractionNode = mock(ResumeExtractionNode.class);
        ResumeEvaluationNode evaluationNode = mock(ResumeEvaluationNode.class);
        ResumeFeedbackNode feedbackNode = mock(ResumeFeedbackNode.class);
        when(extractionNode.execute(any())).thenAnswer(invocation -> {
            ResumeAnalysisState state = invocation.getArgument(0);
            if (state.resumeText().orElseThrow().equals("evidence failure")) {
                throw AiFailureException.evidenceValidation(null);
            }
            throw new ResourceAccessException("provider timeout", new SocketTimeoutException());
        });

        CompiledGraph<ResumeAnalysisState> graph = new ResumeAnalysisGraph(
                extractionNode,
                evaluationNode,
                feedbackNode,
                modelProperties()
        ).resumeAnalysisWorkflowGraph();

        CompletableFuture<ResumeAnalysisState> evidenceRun = CompletableFuture.supplyAsync(
                () -> invoke(graph, "evidence failure")
        );
        CompletableFuture<ResumeAnalysisState> providerRun = CompletableFuture.supplyAsync(
                () -> invoke(graph, "provider failure")
        );
        ResumeAnalysisState evidenceState = evidenceRun.get();
        ResumeAnalysisState providerState = providerRun.get();

        assertEquals(
                AiFailureCategory.EVIDENCE_VALIDATION_ERROR,
                evidenceState.executionSummary().orElseThrow().classifiedFailure().orElseThrow().category()
        );
        assertEquals(
                AiFailureCategory.PROVIDER_TIMEOUT,
                providerState.executionSummary().orElseThrow().classifiedFailure().orElseThrow().category()
        );
        assertNotEquals(
                evidenceState.executionContext().orElseThrow().executionId(),
                providerState.executionContext().orElseThrow().executionId()
        );
        assertEquals("extraction",
                evidenceState.executionSummary().orElseThrow().classifiedFailure().orElseThrow().stageName());
        assertEquals("extraction",
                providerState.executionSummary().orElseThrow().classifiedFailure().orElseThrow().stageName());
        verifyNoInteractions(evaluationNode, feedbackNode);
    }

    private static ResumeAnalysisState invoke(CompiledGraph<ResumeAnalysisState> graph) {
        return invoke(graph, "resume data");
    }

    private static ResumeAnalysisState invoke(CompiledGraph<ResumeAnalysisState> graph, String resumeText) {
        return graph.invokeSync(
                GraphInput.args(Map.of(ResumeAnalysisState.RESUME_TEXT, resumeText)),
                RunnableConfig.empty()
        ).asState();
    }

    private static AiModelProperties modelProperties() {
        return new AiModelProperties(
                AiModelProperties.Provider.OLLAMA,
                "test-model",
                "http://localhost:11434",
                new AiModelProperties.Generation(0.0, null),
                null,
                null
        );
    }
}
