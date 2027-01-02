package com.developercareeros.api.ai.resume;

import com.developercareeros.api.ai.AiExecutionContext;
import com.developercareeros.api.ai.AiExecutionOutcome;
import com.developercareeros.api.ai.AiExecutionSummary;
import com.developercareeros.api.ai.AiFailure;
import com.developercareeros.api.ai.AiFailureClassifier;
import com.developercareeros.api.ai.AiStageExecution;
import com.developercareeros.api.ai.AiWorkflowObservability;
import com.developercareeros.api.ai.config.AiModelProperties;
import lombok.RequiredArgsConstructor;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.RunnableConfig;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ResumeAnalysisService {

    private final CompiledGraph<ResumeAnalysisState> resumeAnalysisGraph;
    private final AiWorkflowObservability observability;
    private final AiModelProperties aiModelProperties;

    public ResumeAnalysisState analyze(String resumeText) {

        if (resumeText == null || resumeText.isBlank()) {
            throw new IllegalArgumentException("Resume text cannot be empty or blank");
        }

        AiExecutionContext context = AiExecutionContext.create(aiModelProperties, Instant.now());
        observability.executionStarted(context);
        boolean summaryRecorded = false;
        try {
            var graphResult = resumeAnalysisGraph.invokeSync(
                    GraphInput.args(
                            Map.of(
                                    ResumeAnalysisState.RESUME_TEXT,
                                    resumeText,
                                    ResumeAnalysisState.EXECUTION_CONTEXT,
                                    context
                            )
                    ),
                    RunnableConfig.empty()
            );

            if (!graphResult.isStateData()) {
                throw new IllegalStateException(
                        "Resume analysis workflow did not return a valid state"
                );
            }

            ResumeAnalysisState finalState = graphResult.asState();
            AiExecutionSummary summary = finalState.executionSummary()
                    .orElseGet(() -> failedSummary(context, finalState.stageExecutions(),
                            new IllegalStateException("Execution summary missing")));
            observability.record(summary);
            summaryRecorded = true;

            if (finalState.analysisStatus().orElse(null)
                    != ResumeAnalysisState.Status.COMPLETED) {
                throw new IllegalStateException(
                        "Resume analysis did not complete successfully. Status: "
                                + finalState.analysisStatus().orElse(null)
                );
            }

            return finalState;
        } catch (RuntimeException exception) {
            if (!summaryRecorded) {
                observability.record(failedSummary(context, List.of(), exception));
            }
            if (exception instanceof IllegalArgumentException
                    || exception instanceof IllegalStateException) {
                throw exception;
            }

            throw new IllegalStateException(
                    "Failed to execute resume analysis workflow",
                    exception
            );
        }
    }

    private static AiExecutionSummary failedSummary(
            AiExecutionContext context,
            List<AiStageExecution> stages,
            RuntimeException exception
    ) {
        AiFailure failure = AiFailureClassifier.classify(exception, "workflow");
        return AiExecutionSummary.completed(
                context,
                stages,
                Instant.now(),
                AiExecutionOutcome.FAILURE,
                failure
        );
    }
}
