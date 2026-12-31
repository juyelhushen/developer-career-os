package com.developercareeros.api.resume.dto;

import com.developercareeros.api.ai.resume.model.ResumeEvaluationResult;
import com.developercareeros.api.ai.resume.model.ResumeExtractionResult;
import com.developercareeros.api.ai.resume.model.ResumeFeedbackResult;

public record ResumeAnalysisResponse(
        String status,
        ResumeExtractionResult extractedInformation,
        ResumeEvaluationResult evaluation,
        ResumeFeedbackResult feedback
) {
}
