package com.developercareeros.api.ai.resume;

import com.developercareeros.api.ai.resume.nodes.ResumeEvaluationNode;
import com.developercareeros.api.ai.resume.nodes.ResumeExtractionNode;
import com.developercareeros.api.ai.resume.nodes.ResumeFeedbackNode;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphDefinition;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.action.AsyncNodeAction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;
import java.util.function.Function;

@Configuration
public class ResumeAnalysisGraph {
    private static final Logger logger = LoggerFactory.getLogger(ResumeAnalysisGraph.class);

    private final ResumeExtractionNode resumeExtractionNode;
    private final ResumeEvaluationNode resumeEvaluationNode;
    private final ResumeFeedbackNode resumeFeedbackNode;

    public ResumeAnalysisGraph(
            ResumeExtractionNode resumeExtractionNode,
            ResumeEvaluationNode resumeEvaluationNode,
            ResumeFeedbackNode resumeFeedbackNode
            ) {
        this.resumeExtractionNode = resumeExtractionNode;
        this.resumeEvaluationNode = resumeEvaluationNode;
        this.resumeFeedbackNode = resumeFeedbackNode;
    }

    @Bean
    public CompiledGraph<ResumeAnalysisState> resumeAnalysisWorkflowGraph() throws GraphStateException {
        return new StateGraph<>(ResumeAnalysisState::new)

                .addNode("resume_input", AsyncNodeAction.node_async(state -> {
                    String resumeText = state.<String>value(ResumeAnalysisState.RESUME_TEXT)
                            .orElse("");
                    return Map.of("inputReceived", !resumeText.isBlank());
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
                                executeStage(state, "extraction", resumeExtractionNode::execute))
                )
                .addNode(
                        "resume_evaluation",
                        AsyncNodeAction.node_async(state ->
                                executeStage(state, "evaluation", resumeEvaluationNode::execute))
                )
                .addNode("resume_feedback",
                        AsyncNodeAction.node_async(state ->
                                executeStage(state, "feedback", resumeFeedbackNode::execute))
                )
                .addNode("resume_completion", AsyncNodeAction.node_async(state -> {
                    if (state.analysisStatus().orElse(null) == ResumeAnalysisState.Status.FAILED) {
                        return Map.of();
                    }
                    return Map.of(
                            ResumeAnalysisState.ANALYSIS_STATUS,
                            ResumeAnalysisState.Status.COMPLETED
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
            Function<ResumeAnalysisState, Map<String, Object>> action
    ) {
        if (state.analysisStatus().orElse(null) == ResumeAnalysisState.Status.FAILED) {
            return Map.of();
        }
        try {
            return action.apply(state);
        } catch (RuntimeException exception) {
            logger.error("Resume analysis {} stage failed.", stage, exception);
            return Map.of(
                    ResumeAnalysisState.ANALYSIS_STATUS,
                    ResumeAnalysisState.Status.FAILED,
                    ResumeAnalysisState.ANALYSIS_FAILURE,
                    stage + " stage failed"
            );
        }
    }
}
