package com.developercareeros.api.resume.web;

import com.developercareeros.api.ai.resume.ResumeAnalysisState;
import com.developercareeros.api.ai.resume.ResumeDocumentAnalysisService;
import com.developercareeros.api.ai.resume.model.ResumeEvaluationResult;
import com.developercareeros.api.ai.resume.model.ResumeExtractionResult;
import com.developercareeros.api.ai.resume.model.ResumeFeedbackResult;
import com.developercareeros.api.careerprofile.security.CurrentUserProvider;
import com.developercareeros.api.common.exception.BusinessException;
import com.developercareeros.api.common.exception.GlobalExceptionHandler;
import com.developercareeros.api.common.exception.ResourceNotFoundException;
import com.developercareeros.api.resume.service.ResumeExtractionService;
import com.developercareeros.api.resume.service.ResumeManagementService;
import com.developercareeros.api.resume.service.ResumeUploadProperties;
import com.developercareeros.api.resume.service.ResumeUploadValidator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ResumeController.class)
@Import(GlobalExceptionHandler.class)
class ResumeAnalysisControllerTests {

    private static final UUID USER_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID DOCUMENT_ID = UUID.fromString("20000000-0000-0000-0000-000000000001");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ResumeManagementService resumeManagementService;

    @MockitoBean
    private CurrentUserProvider currentUserProvider;

    @MockitoBean
    private ResumeUploadValidator resumeUploadValidator;

    @MockitoBean
    private ResumeUploadProperties resumeUploadProperties;

    @MockitoBean
    private ResumeExtractionService resumeExtractionService;

    @MockitoBean
    private ResumeDocumentAnalysisService documentAnalysisService;

    @Test
    void analyzesOwnedDocumentAndReturnsOnlyPublicAnalysisFields() throws Exception {
        when(currentUserProvider.getCurrentUserId()).thenReturn(USER_ID);
        when(documentAnalysisService.analyze(USER_ID, DOCUMENT_ID)).thenReturn(completedState());

        mockMvc.perform(post("/api/v1/resumes/original/{resumeDocumentId}/analysis", DOCUMENT_ID)
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.extractedInformation.skills[0]").value("Java"))
                .andExpect(jsonPath("$.data.evaluation.strengths[0]").value("Evidence-backed experience"))
                .andExpect(jsonPath("$.data.feedback.overallAssessment").value("Clear and relevant"))
                .andExpect(jsonPath("$.data.resumeText").doesNotExist())
                .andExpect(jsonPath("$.data.inputReceived").doesNotExist())
                .andExpect(jsonPath("$.data.analysisFailure").doesNotExist());

        verify(currentUserProvider).getCurrentUserId();
        verify(documentAnalysisService).analyze(USER_ID, DOCUMENT_ID);
    }

    @Test
    void mapsAnalysisBusinessErrorsThroughGlobalHandler() throws Exception {
        when(currentUserProvider.getCurrentUserId()).thenReturn(USER_ID);
        when(documentAnalysisService.analyze(USER_ID, DOCUMENT_ID))
                .thenThrow(new BusinessException(
                        "RESUME_EXTRACTION_NOT_READY",
                        "Resume extraction must be completed before AI analysis."
                ));

        mockMvc.perform(post("/api/v1/resumes/original/{resumeDocumentId}/analysis", DOCUMENT_ID)
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RESUME_EXTRACTION_NOT_READY"));
    }

    @Test
    void mapsOwnershipFailureWithoutLeakingAnalysisDetails() throws Exception {
        when(currentUserProvider.getCurrentUserId()).thenReturn(USER_ID);
        when(documentAnalysisService.analyze(USER_ID, DOCUMENT_ID))
                .thenThrow(new ResourceNotFoundException("Resume document not found."));

        mockMvc.perform(post("/api/v1/resumes/original/{resumeDocumentId}/analysis", DOCUMENT_ID)
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString()))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void mapsUnexpectedAiFailureToSanitizedServerError() throws Exception {
        when(currentUserProvider.getCurrentUserId()).thenReturn(USER_ID);
        when(documentAnalysisService.analyze(USER_ID, DOCUMENT_ID))
                .thenThrow(new IllegalStateException("private prompt and provider details"));

        mockMvc.perform(post("/api/v1/resumes/original/{resumeDocumentId}/analysis", DOCUMENT_ID)
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString()))))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred."));
    }

    private static ResumeAnalysisState completedState() {
        ResumeExtractionResult extraction = new ResumeExtractionResult(
                null,
                List.of("Java"),
                List.of(),
                List.of(),
                List.of(),
                List.of()
        );
        ResumeEvaluationResult evaluation = new ResumeEvaluationResult(
                List.of(),
                List.of("Evidence-backed experience"),
                List.of(),
                List.of(),
                List.of()
        );
        ResumeFeedbackResult feedback = new ResumeFeedbackResult(List.of(), "Clear and relevant");
        return new ResumeAnalysisState(Map.of(
                ResumeAnalysisState.ANALYSIS_STATUS, ResumeAnalysisState.Status.COMPLETED,
                ResumeAnalysisState.EXTRACTED_INFORMATION, extraction,
                ResumeAnalysisState.EVALUATION, evaluation,
                ResumeAnalysisState.FEEDBACK, feedback
        ));
    }
}
