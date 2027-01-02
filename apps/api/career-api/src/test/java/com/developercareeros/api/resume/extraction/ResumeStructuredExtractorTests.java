package com.developercareeros.api.resume.extraction;

import com.developercareeros.api.resume.dto.ResumeStructuredContent;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ResumeStructuredExtractorTests {
    private final ResumeStructuredExtractor extractor = new ResumeStructuredExtractor();

    @Test
    void extractsDeterministicDraftFieldsWithoutInventingMissingValues() {
        String text = """
                Jane Developer
                jane@example.com
                +1 555 123 4567
                https://linkedin.com/in/jane
                https://github.com/jane

                Summary
                Backend engineer with Java experience.

                Skills
                Java, PostgreSQL, Spring

                Education
                Example University

                Certifications
                AWS Certified Developer
                """;

        ResumeStructuredContent content = extractor.extract(text);

        assertThat(content.personal().name()).isEqualTo("Jane Developer");
        assertThat(content.personal().email()).isEqualTo("jane@example.com");
        assertThat(content.personal().linkedinUrl()).contains("linkedin.com");
        assertThat(content.professionalSummary()).contains("Backend engineer");
        assertThat(content.skills()).containsExactly("Java", "PostgreSQL", "Spring");
        assertThat(content.education()).hasSize(1);
        assertThat(content.certifications()).hasSize(1);
    }

    @Test
    void leavesMissingStructuredFieldsAsNullOrEmpty() {
        ResumeStructuredContent content = extractor.extract("Plain text with no headings.");

        assertMissingFields(content);
    }

    @Test
    void extractsSummaryFromIdentifiableProfileSection() {
        ResumeStructuredContent content = extractor.extract("""
                Jane Developer

                Profile
                Backend engineer with Java experience.
                """);

        assertThat(content.professionalSummary())
                .isEqualTo("Backend engineer with Java experience.");
    }

    @Test
    void treatsNullAndEmptyInputAsMissingStructuredContent() {
        assertMissingFields(extractor.extract(null));
        assertMissingFields(extractor.extract(""));
    }

    private static void assertMissingFields(ResumeStructuredContent content) {
        assertThat(content.personal()).isNotNull();
        assertThat(content.personal().name()).isNull();
        assertThat(content.personal().email()).isNull();
        assertThat(content.personal().phone()).isNull();
        assertThat(content.professionalSummary()).isNull();
        assertThat(content.skills()).isEmpty();
        assertThat(content.workExperience()).isEmpty();
        assertThat(content.projects()).isEmpty();
        assertThat(content.education()).isEmpty();
        assertThat(content.certifications()).isEmpty();
    }
}
