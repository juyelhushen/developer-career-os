package com.developercareeros.api.ai.resume;

import com.developercareeros.api.ai.AiExecutionContext;
import com.developercareeros.api.ai.AiExecutionSummary;
import com.developercareeros.api.ai.AiFailure;
import com.developercareeros.api.ai.OllamaIntegrationTestConfiguration;
import com.developercareeros.api.ai.OllamaIntegrationTestSupport;
import com.developercareeros.api.ai.config.AiModelProperties;
import com.developercareeros.api.ai.resume.model.ResumeEvaluationResult;
import com.developercareeros.api.ai.resume.model.ResumeExtractionResult;
import com.developercareeros.api.ai.resume.model.ResumeFeedbackResult;
import com.developercareeros.api.identity.IdentityTestConfiguration;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.RunnableConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.util.StringUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles({"test", "ollama-integration"})
@Import({IdentityTestConfiguration.class, OllamaIntegrationTestConfiguration.class})
@Tag("ollama-integration")
class ResumeAnalysisGraphTest {

    @Autowired
    private CompiledGraph<ResumeAnalysisState> graph;

    @Autowired
    private AiModelProperties aiModelProperties;

    @BeforeEach
    void requireOllamaAvailability() {
        OllamaIntegrationTestSupport.requireAvailable(aiModelProperties);
    }

    @Test
    void shouldExecuteResumeAnalysisGraph() throws Exception {

        String resumeText = """
                Java Developer
                4 years of experience
                Spring Boot, PostgreSQL, REST APIs
                Work Experience:
                Acme Corp, Java Developer, 2022-2025
                Built REST APIs using Spring Boot and PostgreSQL.
                """;

        var result = graph.invokeSync(
                GraphInput.args(Map.of(
                        ResumeAnalysisState.RESUME_TEXT,
                        resumeText
                )),
                RunnableConfig.empty()
        );

        assertTrue(result.isStateData());

        ResumeAnalysisState finalState = result.asState();

        assertEquals(
                resumeText,
                finalState.resumeText().orElseThrow()
        );

        assertTrue(
                finalState.<Boolean>value("inputReceived").orElse(false)
        );

        assertEquals(
                ResumeAnalysisState.Status.COMPLETED,
                finalState.analysisStatus().orElseThrow(),
                failureDiagnostic(finalState)
        );

        ResumeExtractionResult extractedInformation =
                finalState.extractedInformation().orElseThrow();

        assertNotNull(extractedInformation);
        assertNotNull(extractedInformation.skills());
        assertNotNull(extractedInformation.workExperience());
        assertNotNull(extractedInformation.projects());
        assertNotNull(extractedInformation.education());
        assertNotNull(extractedInformation.certifications());

        assertTrue(
                !extractedInformation.skills().isEmpty()
                        || !extractedInformation.workExperience().isEmpty()
                        || !extractedInformation.projects().isEmpty()
                        || (extractedInformation.professionalSummary() != null
                        && !extractedInformation.professionalSummary().isBlank()),
                "AI should extract at least one meaningful resume section"
        );

        ResumeEvaluationResult evaluation =
                finalState.evaluation().orElseThrow();

        assertNotNull(evaluation);
        assertNotNull(evaluation.skillEvidence());
        assertNotNull(evaluation.strengths());
        assertNotNull(evaluation.missingInformation());
        assertNotNull(evaluation.improvementAreas());
        assertNotNull(evaluation.factualWarnings());

        ResumeFeedbackResult feedback =
                finalState.feedback().orElseThrow();

        assertNotNull(feedback);
        assertNotNull(feedback.recommendations());

    }

    private static String failureDiagnostic(ResumeAnalysisState state) {
        AiExecutionSummary summary = state.executionSummary().orElse(null);
        AiExecutionContext context = summary == null
                ? state.executionContext().orElse(null)
                : summary.context();
        AiFailure failure = summary == null ? null : summary.classifiedFailure().orElse(null);

        return "Ollama integration execution failed: executionId="
                + (context == null ? "unknown" : context.executionId())
                + ", provider=" + (context == null ? "unknown" : context.provider())
                + ", model=" + safeModelTag(context)
                + ", stage=" + (failure == null ? "unknown" : failure.stageName())
                + ", category=" + (failure == null ? "unknown" : failure.category())
                + ", errorCode=" + (failure == null ? "unknown" : failure.errorCode());
    }

    private static String safeModelTag(AiExecutionContext context) {
        if (context == null) {
            return "unknown";
        }
        String model = context.modelIdentity().configuredModelTag();
        if (!StringUtils.hasText(model)) {
            return "unknown";
        }
        StringBuilder safe = new StringBuilder();
        model.codePoints()
                .filter(codePoint -> !Character.isISOControl(codePoint))
                .limit(64)
                .forEach(safe::appendCodePoint);
        return safe.isEmpty() ? "unknown" : safe.toString();
    }
}
