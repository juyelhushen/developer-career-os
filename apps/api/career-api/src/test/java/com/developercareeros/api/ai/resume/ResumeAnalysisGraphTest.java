package com.developercareeros.api.ai.resume;

import com.developercareeros.api.ai.resume.model.ResumeEvaluationResult;
import com.developercareeros.api.ai.resume.model.ResumeFeedbackResult;
import com.developercareeros.api.ai.resume.nodes.ResumeEvaluationNode;
import com.developercareeros.api.ai.resume.nodes.ResumeExtractionNode;
import com.developercareeros.api.ai.resume.model.ResumeExtractionResult;
import com.developercareeros.api.ai.resume.nodes.ResumeFeedbackNode;
import com.developercareeros.api.identity.IdentityTestConfiguration;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.RunnableConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
@Import(IdentityTestConfiguration.class)
class ResumeAnalysisGraphTest {

    @Autowired
    private ResumeExtractionNode resumeExtractionNode;

    @Autowired
    private ResumeEvaluationNode resumeEvaluationNode;

    @Autowired
    private ResumeFeedbackNode resumeFeedbackNode;

    @Test
    void shouldExecuteResumeValidationGraph() throws Exception {

        CompiledGraph<ResumeAnalysisState> graph =
                new ResumeAnalysisGraph(
                        resumeExtractionNode,
                        resumeEvaluationNode,
                        resumeFeedbackNode
                ).resumeAnalysisGraph();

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
                "READY",
                finalState.<String>value("analysisStatus").orElseThrow()
        );

        ResumeExtractionResult extractedInformation =
                finalState.extractedInformation().orElseThrow();

        assertNotNull(extractedInformation);
        assertNotNull(extractedInformation.skills());
        assertNotNull(extractedInformation.workExperience());
        assertNotNull(extractedInformation.projects());
        assertNotNull(extractedInformation.education());
        assertNotNull(extractedInformation.certifications());

        System.out.println("Extracted resume information:");
        System.out.println(extractedInformation);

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

        System.out.println("Resume evaluation:");
        System.out.println(evaluation);

        ResumeFeedbackResult feedback =
                finalState.feedback().orElseThrow();

        assertNotNull(feedback);
        assertNotNull(feedback.recommendations());

        System.out.println("Resume feedback:");
        System.out.println(feedback);
    }
}
