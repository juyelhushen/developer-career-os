package com.developercareeros.api.ai.resume;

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

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        graph = mock(CompiledGraph.class);
        service = new ResumeAnalysisService(graph);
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
        assertEquals(Map.of(ResumeAnalysisState.RESUME_TEXT, resumeText), inputCaptor.getValue().value());
        RunnableConfig expectedConfig = RunnableConfig.empty();
        RunnableConfig actualConfig = configCaptor.getValue();
        assertEquals(expectedConfig.threadId(), actualConfig.threadId());
        assertEquals(expectedConfig.checkPointId(), actualConfig.checkPointId());
        assertEquals(expectedConfig.nextNode(), actualConfig.nextNode());
        assertEquals(expectedConfig.streamMode(), actualConfig.streamMode());
        assertEquals(expectedConfig.recursionLimit(), actualConfig.recursionLimit());
        assertEquals(expectedConfig.metadataKeys(), actualConfig.metadataKeys());
        assertEquals(expectedConfig.isCloneStateDisabled(), actualConfig.isCloneStateDisabled());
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
        when(result.asState()).thenReturn(stateWithStatus(ResumeAnalysisState.Status.FAILED));
        when(graph.invokeSync(any(GraphInput.class), any(RunnableConfig.class))).thenReturn(result);

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> service.analyze("resume")
        );

        assertEquals("Resume analysis did not complete successfully. Status: FAILED", exception.getMessage());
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
}
