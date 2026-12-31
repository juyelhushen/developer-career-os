package com.developercareeros.api.ai.resume;

import lombok.RequiredArgsConstructor;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.RunnableConfig;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class ResumeAnalysisService {

    private final CompiledGraph<ResumeAnalysisState> resumeAnalysisGraph;

    public ResumeAnalysisState analyze(String resumeText) {

        if (resumeText == null || resumeText.isBlank()) {
            throw new IllegalArgumentException("Resume text cannot be empty or blank");
        }

        try {
            var graphResult = resumeAnalysisGraph.invokeSync(
                    GraphInput.args(
                            Map.of(
                                    ResumeAnalysisState.RESUME_TEXT,
                                    resumeText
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

            if (finalState.analysisStatus().orElse(null)
                    != ResumeAnalysisState.Status.COMPLETED) {
                throw new IllegalStateException(
                        "Resume analysis did not complete successfully. Status: "
                                + finalState.analysisStatus().orElse(null)
                );
            }

            return finalState;
        } catch (RuntimeException exception) {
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
}
