package com.developercareeros.api.ai.resume;

import com.developercareeros.api.common.exception.BusinessException;
import com.developercareeros.api.resume.domain.ResumeExtractionStatus;
import com.developercareeros.api.resume.dto.ResumeExtractedContentResponse;
import com.developercareeros.api.resume.dto.ResumeExtractionResponse;
import com.developercareeros.api.resume.service.ResumeExtractionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ResumeDocumentAnalysisServiceTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID DOCUMENT_ID = UUID.randomUUID();

    private ResumeExtractionService extractionService;
    private ResumeAnalysisService analysisService;
    private ResumeDocumentAnalysisService service;

    @BeforeEach
    void setUp() {
        extractionService = mock(ResumeExtractionService.class);
        analysisService = mock(ResumeAnalysisService.class);
        service = new ResumeDocumentAnalysisService(extractionService, analysisService);
    }

    @Test
    void analyzesCompletedExtractionTextAndReturnsAnalysisState() {
        String text = "Resume with Java and Spring experience";
        ResumeAnalysisState expected = new ResumeAnalysisState(Map.of(
                ResumeAnalysisState.ANALYSIS_STATUS,
                ResumeAnalysisState.Status.COMPLETED
        ));
        when(extractionService.content(USER_ID, DOCUMENT_ID))
                .thenReturn(content(ResumeExtractionStatus.COMPLETED.name(), text));
        when(analysisService.analyze(text)).thenReturn(expected);

        assertSame(expected, service.analyze(USER_ID, DOCUMENT_ID));

        verify(extractionService).content(USER_ID, DOCUMENT_ID);
        verify(analysisService).analyze(text);
    }

    @Test
    void rejectsExtractionThatHasNotCompleted() {
        when(extractionService.content(USER_ID, DOCUMENT_ID))
                .thenReturn(content(ResumeExtractionStatus.PROCESSING.name(), "resume text"));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.analyze(USER_ID, DOCUMENT_ID)
        );

        assertEquals("RESUME_EXTRACTION_NOT_READY", exception.getCode());
        verifyNoInteractions(analysisService);
    }

    @Test
    void rejectsNullOrBlankExtractedText() {
        for (String text : new String[]{null, " \t\n "}) {
            when(extractionService.content(USER_ID, DOCUMENT_ID))
                    .thenReturn(content(ResumeExtractionStatus.COMPLETED.name(), text));

            BusinessException exception = assertThrows(
                    BusinessException.class,
                    () -> service.analyze(USER_ID, DOCUMENT_ID)
            );

            assertEquals("RESUME_TEXT_UNAVAILABLE", exception.getCode());
        }
        verifyNoInteractions(analysisService);
    }

    @Test
    void propagatesExtractionServiceException() {
        RuntimeException failure = new RuntimeException("extraction lookup failed");
        when(extractionService.content(USER_ID, DOCUMENT_ID)).thenThrow(failure);

        assertSame(failure, assertThrows(
                RuntimeException.class,
                () -> service.analyze(USER_ID, DOCUMENT_ID)
        ));
        verifyNoInteractions(analysisService);
    }

    @Test
    void propagatesAiAnalysisException() {
        String text = "Resume text";
        RuntimeException failure = new RuntimeException("AI workflow failed");
        when(extractionService.content(USER_ID, DOCUMENT_ID))
                .thenReturn(content(ResumeExtractionStatus.COMPLETED.name(), text));
        when(analysisService.analyze(text)).thenThrow(failure);

        assertSame(failure, assertThrows(
                RuntimeException.class,
                () -> service.analyze(USER_ID, DOCUMENT_ID)
        ));

        verify(analysisService).analyze(text);
    }

    private static ResumeExtractedContentResponse content(String status, String rawText) {
        ResumeExtractionResponse extraction = new ResumeExtractionResponse(
                null, DOCUMENT_ID, status, 1, null, 0, 0, false,
                null, null, null, null, null, null
        );
        return new ResumeExtractedContentResponse(extraction, rawText, null, null);
    }
}
