package com.developercareeros.api.ai.resume;

import com.developercareeros.api.common.exception.BusinessException;
import com.developercareeros.api.resume.domain.ResumeExtractionStatus;
import com.developercareeros.api.resume.dto.ResumeExtractedContentResponse;
import com.developercareeros.api.resume.service.ResumeExtractionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ResumeDocumentAnalysisService {

    private final ResumeExtractionService extractionService;
    private final ResumeAnalysisService analysisService;

    public ResumeAnalysisState analyze(UUID userId, UUID resumeDocumentId) {

        if (userId == null || resumeDocumentId == null) {
            throw new IllegalArgumentException(
                    "User ID and resume document ID are required."
            );
        }

        // Step 1: Retrieve extracted resume content.
        // ResumeExtractionService performs document ownership validation.
        ResumeExtractedContentResponse extractedContent =
                extractionService.content(userId, resumeDocumentId);

        // Step 2: Ensure extraction has completed successfully.
        if (!ResumeExtractionStatus.COMPLETED.name().equals(extractedContent.extraction().status())) {
            throw new BusinessException(
                    "RESUME_EXTRACTION_NOT_READY",
                    "Resume extraction must be completed before AI analysis."
            );
        }

        // Step 3: Validate extracted raw text.
        String resumeText = extractedContent.rawText();

        if (resumeText == null || resumeText.isBlank()) {
            throw new BusinessException(
                    "RESUME_TEXT_UNAVAILABLE",
                    "Extracted resume text is empty or unavailable."
            );
        }

        // Step 4: Execute the LangGraph AI analysis workflow.
        return analysisService.analyze(resumeText);
    }

}

