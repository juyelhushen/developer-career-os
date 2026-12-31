package com.developercareeros.api.ai.resume;

import com.developercareeros.api.ai.resume.nodes.ResumeEvaluationNode;
import com.developercareeros.api.ai.resume.nodes.ResumeExtractionNode;
import com.developercareeros.api.ai.resume.nodes.ResumeFeedbackNode;
import lombok.RequiredArgsConstructor;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphDefinition;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.action.AsyncNodeAction;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

@Configuration
public class ResumeAnalysisGraph {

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

    public CompiledGraph<ResumeAnalysisState> resumeAnalysisGraph() throws GraphStateException {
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

                    return Map.of("analysisStatus", "READY");
                }))

                .addNode(
                        "resume_extraction",
                        AsyncNodeAction.node_async(resumeExtractionNode::execute)
                )
                .addNode(
                        "resume_evaluation",
                        AsyncNodeAction.node_async(resumeEvaluationNode::execute)
                )
                .addNode("resume_feedback",
                        AsyncNodeAction.node_async(resumeFeedbackNode::execute)
                )

                .addEdge(GraphDefinition.START, "resume_input")
                .addEdge("resume_input", "resume_validation")
                .addEdge("resume_validation", "resume_extraction")
                .addEdge("resume_extraction", "resume_evaluation")
                .addEdge("resume_evaluation", "resume_feedback")
                .addEdge("resume_feedback", GraphDefinition.END)
                .compile();
    }
}
