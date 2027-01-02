package com.developercareeros.api.ai;

import com.developercareeros.api.ai.resume.ResumeAnalysisOutputValidator;
import com.developercareeros.api.ai.resume.ResumeEvidenceResolver;
import com.developercareeros.api.ai.resume.model.ResumeFeedbackResult;
import org.junit.jupiter.api.Test;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;

import java.net.ConnectException;
import java.net.SocketTimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AiFailureClassifierTests {

    @Test
    void classifiesConnectionFailureThroughWrappedProviderException() {
        Throwable failure = new IllegalStateException(
                "wrapper",
                new ResourceAccessException("transport failure", new ConnectException("refused"))
        );

        assertCategory(AiFailureCategory.PROVIDER_UNAVAILABLE, failure);
    }

    @Test
    void classifiesProviderTimeoutThroughWrappedResourceAccessException() {
        Throwable failure = new ResourceAccessException(
                "transport failure",
                new SocketTimeoutException("timed out")
        );

        assertCategory(AiFailureCategory.PROVIDER_TIMEOUT, failure);
    }

    @Test
    void classifiesOtherSpringAiAndRestClientFailuresAsProviderErrors() {
        assertCategory(
                AiFailureCategory.PROVIDER_ERROR,
                new IllegalStateException("wrapper", new NonTransientAiException("provider rejected request"))
        );
        assertCategory(
                AiFailureCategory.PROVIDER_ERROR,
                new RestClientException("provider returned an error")
        );
    }

    @Test
    void classifiesMalformedStructuredOutput() {
        BeanOutputConverter<ResumeFeedbackResult> converter =
                new BeanOutputConverter<>(ResumeFeedbackResult.class);
        AiFailureException failure = assertThrows(
                AiFailureException.class,
                () -> AiStructuredOutput.convert("{", converter)
        );

        assertEquals(
                AiFailureCategory.STRUCTURED_OUTPUT_ERROR,
                AiFailureClassifier.classify(failure, "feedback").category()
        );
    }

    @Test
    void classifiesValidatorAndResolverFailuresSeparately() {
        AiFailureException outputFailure = assertThrows(
                AiFailureException.class,
                () -> new ResumeAnalysisOutputValidator().validate(
                        (com.developercareeros.api.ai.resume.model.ResumeExtractionResult) null
                )
        );
        AiFailureException evidenceFailure = assertThrows(
                AiFailureException.class,
                () -> new ResumeEvidenceResolver().resolve("resume content", "unmatched quotation")
        );

        assertEquals(
                AiFailureCategory.OUTPUT_VALIDATION_ERROR,
                AiFailureClassifier.classify(outputFailure, "extraction").category()
        );
        assertEquals(
                AiFailureCategory.EVIDENCE_VALIDATION_ERROR,
                AiFailureClassifier.classify(evidenceFailure, "evaluation").category()
        );
    }

    @Test
    void classifiesUnexpectedApplicationFailuresAsWorkflowErrorsWithoutLeakingMessages() {
        AiFailure classified = AiFailureClassifier.classify(
                new IllegalStateException("sensitive diagnostic should not be copied"),
                "evaluation"
        );

        assertEquals(AiFailureCategory.WORKFLOW_ERROR, classified.category());
        assertEquals("evaluation", classified.stageName());
        assertFalse(classified.safeDescription().contains("sensitive"));
        assertFalse(classified.errorCode().contains("sensitive"));
    }

    private static void assertCategory(AiFailureCategory expected, Throwable failure) {
        assertEquals(expected, AiFailureClassifier.classify(failure, "extraction").category());
    }
}
