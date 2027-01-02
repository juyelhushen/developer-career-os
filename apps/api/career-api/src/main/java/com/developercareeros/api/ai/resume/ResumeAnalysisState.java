package com.developercareeros.api.ai.resume;

import com.developercareeros.api.ai.AiExecutionContext;
import com.developercareeros.api.ai.AiExecutionSummary;
import com.developercareeros.api.ai.AiFailure;
import com.developercareeros.api.ai.AiStageExecution;
import com.developercareeros.api.ai.resume.model.ResumeEvaluationResult;
import com.developercareeros.api.ai.resume.model.ResumeExtractionResult;
import com.developercareeros.api.ai.resume.model.ResumeFeedbackResult;
import org.bsc.langgraph4j.state.AgentState;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public class ResumeAnalysisState extends AgentState {

    public static final String RESUME_TEXT = "resumeText";
    public static final String EXTRACTED_INFORMATION = "extractedInformation";
    public static final String EVALUATION = "evaluation";
    public static final String FEEDBACK = "feedback";
    public static final String ANALYSIS_STATUS = "analysisStatus";
    public static final String ANALYSIS_FAILURE = "analysisFailure";
    public static final String EXECUTION_CONTEXT = "aiExecutionContext";
    public static final String STAGE_EXECUTIONS = "aiStageExecutions";
    public static final String EXECUTION_SUMMARY = "aiExecutionSummary";
    public static final String EXECUTION_FAILURE = "aiExecutionFailure";

    public enum Status {
        READY,
        PROCESSING,
        COMPLETED,
        FAILED
    }

    /**
     * Constructs an AgentState with the given initial data.
     *
     * @param initData the initial data for the agent state
     */
    public ResumeAnalysisState(Map<String, Object> initData) {
        super(initData);
    }

    public Optional<String> resumeText() {
        return value(RESUME_TEXT);
    }

    public Optional<ResumeExtractionResult> extractedInformation() {
        return value(EXTRACTED_INFORMATION);
    }

    public Optional<ResumeEvaluationResult> evaluation() {
        return value(EVALUATION);
    }

    public Optional<ResumeFeedbackResult> feedback() {
        return value(FEEDBACK);
    }

    public Optional<Status> analysisStatus() {
        return value(ANALYSIS_STATUS);
    }

    public Optional<String> analysisFailure() {
        return value(ANALYSIS_FAILURE);
    }

    public Optional<AiExecutionContext> executionContext() {
        return value(EXECUTION_CONTEXT);
    }

    public List<AiStageExecution> stageExecutions() {
        return this.<List<AiStageExecution>>value(STAGE_EXECUTIONS).orElse(List.of());
    }

    public Optional<AiExecutionSummary> executionSummary() {
        return value(EXECUTION_SUMMARY);
    }

    public Optional<AiFailure> executionFailure() {
        return value(EXECUTION_FAILURE);
    }

}
