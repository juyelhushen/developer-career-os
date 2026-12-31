package com.developercareeros.api.ai.resume;

import com.developercareeros.api.ai.resume.model.ResumeEvaluationResult;
import com.developercareeros.api.ai.resume.model.ResumeExtractionResult;
import com.developercareeros.api.ai.resume.model.ResumeFeedbackResult;
import org.bsc.langgraph4j.state.AgentState;

import java.util.Map;
import java.util.Optional;

public class ResumeAnalysisState extends AgentState {

    public static final String RESUME_TEXT = "resumeText";
    public static final String EXTRACTED_INFORMATION = "extractedInformation";
    public static final String EVALUATION = "evaluation";
    public static final String FEEDBACK = "feedback";
    public static final String ANALYSIS_STATUS = "analysisStatus";
    public static final String ANALYSIS_FAILURE = "analysisFailure";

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

}
