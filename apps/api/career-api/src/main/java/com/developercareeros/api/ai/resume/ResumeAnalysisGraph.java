package com.developercareeros.api.ai.resume;

import com.developercareeros.api.ai.AiExecutionContext;
import com.developercareeros.api.ai.AiExecutionOutcome;
import com.developercareeros.api.ai.AiExecutionSummary;
import com.developercareeros.api.ai.AiFailure;
import com.developercareeros.api.ai.AiFailureClassifier;
import com.developercareeros.api.ai.AiStageExecution;
import com.developercareeros.api.ai.config.AiModelProperties;
import com.developercareeros.api.ai.resume.nodes.ResumeEvaluationNode;
import com.developercareeros.api.ai.resume.nodes.ResumeExtractionNode;
import com.developercareeros.api.ai.resume.nodes.ResumeFeedbackNode;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphDefinition;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.action.AsyncNodeAction;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

@Configuration
public class ResumeAnalysisGraph {
    private final ResumeExtractionNode resumeExtractionNode;
    private final ResumeEvaluationNode resumeEvaluationNode;
    private final ResumeFeedbackNode resumeFeedbackNode;
    private final AiModelProperties aiModelProperties;

    public ResumeAnalysisGraph(
            ResumeExtractionNode resumeExtractionNode,
            ResumeEvaluationNode resumeEvaluationNode,
            ResumeFeedbackNode resumeFeedbackNode,
            AiModelProperties aiModelProperties
            ) {
        this.resumeExtractionNode = resumeExtractionNode;
        this.resumeEvaluationNode = resumeEvaluationNode;
        this.resumeFeedbackNode = resumeFeedbackNode;
        this.aiModelProperties = aiModelProperties;
    }

    @Bean
    public CompiledGraph<ResumeAnalysisState> resumeAnalysisWorkflowGraph() throws GraphStateException {
        return new StateGraph<>(ResumeAnalysisState::new)

                .addNode("resume_input", AsyncNodeAction.node_async(state -> {
                    String resumeText = state.<String>value(ResumeAnalysisState.RESUME_TEXT)
                            .orElse("");
                    AiExecutionContext executionContext = state.executionContext()
                            .orElseGet(() -> AiExecutionContext.create(aiModelProperties, Instant.now()));
                    return Map.of(
                            "inputReceived", !resumeText.isBlank(),
                            ResumeAnalysisState.EXECUTION_CONTEXT, executionContext,
                            ResumeAnalysisState.STAGE_EXECUTIONS, List.of()
                    );
                }))

                .addNode("resume_validation", AsyncNodeAction.node_async(state -> {
                    boolean inputReceived = state
                            .<Boolean>value("inputReceived")
                            .orElse(false);

                    if (!inputReceived) {
                        throw new IllegalArgumentException(
                                "Resume text cannot be empty"
                        );
                    }

                    return Map.of(
                            ResumeAnalysisState.ANALYSIS_STATUS,
                            ResumeAnalysisState.Status.READY
                    );
                }))

                .addNode("resume_processing", AsyncNodeAction.node_async(state ->
                        Map.of(
                                ResumeAnalysisState.ANALYSIS_STATUS,
                                ResumeAnalysisState.Status.PROCESSING
                        )))
                .addNode(
                        "resume_extraction",
                        AsyncNodeAction.node_async(state ->
                                executeStage(
                                        state,
                                        "extraction",
                                        ResumeAnalysisVersions.EXTRACTION_PROMPT_VERSION,
                                        resumeExtractionNode::execute
                                ))
                )
                .addNode(
                        "resume_evaluation",
                        AsyncNodeAction.node_async(state ->
                                executeStage(
                                        state,
                                        "evaluation",
                                        ResumeAnalysisVersions.EVALUATION_PROMPT_VERSION,
                                        resumeEvaluationNode::execute
                                ))
                )
                .addNode("resume_feedback",
                        AsyncNodeAction.node_async(state ->
                                executeStage(
                                        state,
                                        "feedback",
                                        ResumeAnalysisVersions.FEEDBACK_PROMPT_VERSION,
                                        resumeFeedbackNode::execute
                                ))
                )
                .addNode("resume_completion", AsyncNodeAction.node_async(state -> {
                    AiExecutionOutcome outcome = state.analysisStatus().orElse(null)
                            == ResumeAnalysisState.Status.FAILED
                            ? AiExecutionOutcome.FAILURE
                            : AiExecutionOutcome.SUCCESS;
                    AiExecutionSummary summary = AiExecutionSummary.completed(
                            state.executionContext().orElseThrow(),
                            state.stageExecutions(),
                            Instant.now(),
                            outcome,
                            state.executionFailure().orElse(null)
                    );
                    if (state.analysisStatus().orElse(null) == ResumeAnalysisState.Status.FAILED) {
                        return Map.of(ResumeAnalysisState.EXECUTION_SUMMARY, summary);
                    }
                    return Map.of(
                            ResumeAnalysisState.ANALYSIS_STATUS,
                            ResumeAnalysisState.Status.COMPLETED,
                            ResumeAnalysisState.EXECUTION_SUMMARY,
                            summary
                    );
                }))

                .addEdge(GraphDefinition.START, "resume_input")
                .addEdge("resume_input", "resume_validation")
                .addEdge("resume_validation", "resume_processing")
                .addEdge("resume_processing", "resume_extraction")
                .addEdge("resume_extraction", "resume_evaluation")
                .addEdge("resume_evaluation", "resume_feedback")
                .addEdge("resume_feedback", "resume_completion")
                .addEdge("resume_completion", GraphDefinition.END)
                .compile();
    }

    private Map<String, Object> executeStage(
            ResumeAnalysisState state,
            String stage,
            String promptVersion,
            Function<ResumeAnalysisState, Map<String, Object>> action
    ) {
        if (state.analysisStatus().orElse(null) == ResumeAnalysisState.Status.FAILED) {
            return Map.of();
        }
        Instant stageStartedAt = Instant.now();
        try {
            Map<String, Object> stageResult = action.apply(state);
            return withStageExecution(
                    state,
                    stageResult,
                    stage,
                    promptVersion,
                    stageStartedAt,
                    AiExecutionOutcome.SUCCESS
            );
        } catch (RuntimeException exception) {
            AiFailure failure = AiFailureClassifier.classify(exception, stage);
            Map<String, Object> update = withStageExecution(
                    state,
                    Map.of(
                            ResumeAnalysisState.ANALYSIS_STATUS,
                            ResumeAnalysisState.Status.FAILED,
                            ResumeAnalysisState.ANALYSIS_FAILURE,
                            stage + " stage failed"
                    ),
                    stage,
                    promptVersion,
                    stageStartedAt,
                    AiExecutionOutcome.FAILURE
            );
            Map<String, Object> failureUpdate = new java.util.HashMap<>(update);
            failureUpdate.put(ResumeAnalysisState.EXECUTION_FAILURE, failure);
            return Map.copyOf(failureUpdate);
        }
    }

    private static Map<String, Object> withStageExecution(
            ResumeAnalysisState state,
            Map<String, Object> stageResult,
            String stage,
            String promptVersion,
            Instant startedAt,
            AiExecutionOutcome outcome
    ) {
        List<AiStageExecution> executions = new ArrayList<>(state.stageExecutions());
        executions.add(AiStageExecution.completed(stage, promptVersion, startedAt, Instant.now(), outcome));

        Map<String, Object> update = new java.util.HashMap<>(stageResult);
        update.put(ResumeAnalysisState.STAGE_EXECUTIONS, List.copyOf(executions));
        return Map.copyOf(update);
    }
}
