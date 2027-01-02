package com.developercareeros.api.ai.resume;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResumeEvidenceResolverTests {

    private final ResumeEvidenceResolver resolver = new ResumeEvidenceResolver();

    @Test
    void resolvesExactQuotationAndJavaOffsets() {
        String resume = "Built Java services.";
        EvidenceReference reference = resolver.resolve(resume, "Java services");

        assertThat(reference.quote()).isEqualTo("Java services");
        assertThat(resume.substring(reference.startOffset(), reference.endOffset()))
                .isEqualTo(reference.quote());
    }

    @Test
    void resolvesQuotesAtBeginningAndEnd() {
        String resume = "Java services\nBuilt REST APIs";
        EvidenceReference beginning = resolver.resolve(resume, "Java services");
        EvidenceReference end = resolver.resolve(resume, "Built REST APIs");

        assertThat(beginning.startOffset()).isZero();
        assertThat(resume.substring(beginning.startOffset(), beginning.endOffset()))
                .isEqualTo(beginning.quote());
        assertThat(end.endOffset()).isEqualTo(resume.length());
        assertThat(resume.substring(end.startOffset(), end.endOffset()))
                .isEqualTo(end.quote());
    }

    @Test
    void rejectsMissingBlankNullAndAmbiguousQuotes() {
        assertInvalid(null, "Java");
        assertInvalid("Resume", null);
        assertInvalid("Resume", " \t ");
        assertInvalid("Uses Kotlin", "Java");
        assertInvalid("Java and Java", "Java");
    }

    private void assertInvalid(String resume, String quote) {
        assertThatThrownBy(() -> resolver.resolve(resume, quote))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
