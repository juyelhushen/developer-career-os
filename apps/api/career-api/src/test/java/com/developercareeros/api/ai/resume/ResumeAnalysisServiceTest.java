package com.developercareeros.api.ai.resume;

import com.developercareeros.api.ai.AiFailure;
import com.developercareeros.api.ai.AiFailureCategory;
import com.developercareeros.api.ai.AiWorkflowObservability;
import com.developercareeros.api.ai.config.AiModelProperties;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.GraphResult;
import org.bsc.langgraph4j.RunnableConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ResumeAnalysisServiceTest {

    private CompiledGraph<ResumeAnalysisState> graph;
    private ResumeAnalysisService service;
    private AiWorkflowObservability observability;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        graph = mock(CompiledGraph.class);
        observability = mock(AiWorkflowObservability.class);
        service = new ResumeAnalysisService(graph, observability, modelProperties());
    }

    @Test
    void rejectsNullResumeTextWithoutInvokingGraph() {
        assertThrows(IllegalArgumentException.class, () -> service.analyze(null));

        verifyNoInteractions(graph);
    }

    @Test
    void rejectsBlankResumeTextWithoutInvokingGraph() {
        assertThrows(IllegalArgumentException.class, () -> service.analyze(" \t\n "));

        verifyNoInteractions(graph);
    }

    @Test
    void invokesGraphWithResumeTextAndEmptyRunnableConfig() {
        String resumeText = "Java developer with Spring experience";
        ResumeAnalysisState state = stateWithStatus(ResumeAnalysisState.Status.COMPLETED);
        GraphResult result = mock(GraphResult.class);
        when(result.isStateData()).thenReturn(true);
        when(result.asState()).thenReturn(state);
        when(graph.invokeSync(any(GraphInput.class), any(RunnableConfig.class))).thenReturn(result);

        assertSame(state, service.analyze(resumeText));

        ArgumentCaptor<GraphInput> inputCaptor = ArgumentCaptor.forClass(GraphInput.class);
        ArgumentCaptor<RunnableConfig> configCaptor = ArgumentCaptor.forClass(RunnableConfig.class);
        verify(graph).invokeSync(inputCaptor.capture(), configCaptor.capture());
        assertEquals(resumeText, inputCaptor.getValue().value().get(ResumeAnalysisState.RESUME_TEXT));
        org.junit.jupiter.api.Assertions.assertInstanceOf(
                com.developercareeros.api.ai.AiExecutionContext.class,
                inputCaptor.getValue().value().get(ResumeAnalysisState.EXECUTION_CONTEXT)
        );
        RunnableConfig expectedConfig = RunnableConfig.empty();
        RunnableConfig actualConfig = configCaptor.getValue();
        assertEquals(expectedConfig.threadId(), actualConfig.threadId());
        assertEquals(expectedConfig.checkPointId(), actualConfig.checkPointId());
        assertEquals(expectedConfig.nextNode(), actualConfig.nextNode());
        assertEquals(expectedConfig.streamMode(), actualConfig.streamMode());
        assertEquals(expectedConfig.recursionLimit(), actualConfig.recursionLimit());
        assertEquals(expectedConfig.metadataKeys(), actualConfig.metadataKeys());
        assertEquals(expectedConfig.isCloneStateDisabled(), actualConfig.isCloneStateDisabled());
        verify(observability).executionStarted(any());
        verify(observability).record(any());
    }

    @Test
    void rejectsGraphResultWithoutStateData() {
        when(graph.invokeSync(any(GraphInput.class), any(RunnableConfig.class)))
                .thenReturn(GraphResult.empty());

        assertThrows(IllegalStateException.class, () -> service.analyze("resume"));

        verify(graph).invokeSync(any(GraphInput.class), any(RunnableConfig.class));
    }

    @Test
    void rejectsFailedAnalysisState() {
        GraphResult result = mock(GraphResult.class);
        when(result.isStateData()).thenReturn(true);
        when(result.asState()).thenReturn(new ResumeAnalysisState(Map.of(
                ResumeAnalysisState.ANALYSIS_STATUS,
                ResumeAnalysisState.Status.FAILED,
                ResumeAnalysisState.EXECUTION_FAILURE,
                AiFailure.create(AiFailureCategory.PROVIDER_ERROR, "evaluation")
        )));
        when(graph.invokeSync(any(GraphInput.class), any(RunnableConfig.class))).thenReturn(result);

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> service.analyze("resume")
        );

        assertEquals("Resume analysis did not complete successfully. Status: FAILED", exception.getMessage());
        org.junit.jupiter.api.Assertions.assertFalse(exception.getMessage().contains("AI_PROVIDER_ERROR"));
        verify(observability).record(any());
    }

    @Test
    void wrapsUnexpectedGraphExecutionException() {
        RuntimeException cause = new RuntimeException("graph execution failed");
        when(graph.invokeSync(any(GraphInput.class), any(RunnableConfig.class))).thenThrow(cause);

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> service.analyze("resume")
        );

        assertEquals("Failed to execute resume analysis workflow", exception.getMessage());
        assertSame(cause, exception.getCause());
    }

    @Test
    void returnsCompletedAnalysisState() {
        ResumeAnalysisState state = stateWithStatus(ResumeAnalysisState.Status.COMPLETED);
        GraphResult result = mock(GraphResult.class);
        when(result.isStateData()).thenReturn(true);
        when(result.asState()).thenReturn(state);
        when(graph.invokeSync(any(GraphInput.class), any(RunnableConfig.class))).thenReturn(result);

        assertSame(state, service.analyze("resume"));

        verify(graph).invokeSync(any(GraphInput.class), any(RunnableConfig.class));
    }

    private static ResumeAnalysisState stateWithStatus(ResumeAnalysisState.Status status) {
        return new ResumeAnalysisState(Map.of(ResumeAnalysisState.ANALYSIS_STATUS, status));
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
