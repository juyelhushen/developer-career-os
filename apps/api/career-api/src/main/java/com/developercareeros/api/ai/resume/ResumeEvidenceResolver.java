package com.developercareeros.api.ai.resume;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ResumeEvidenceResolver {

    public EvidenceReference resolve(String resumeText, String proposedQuote) {
        if (resumeText == null || proposedQuote == null || proposedQuote.isBlank()) {
            throw invalid("resume text and evidence quote are required");
        }

        int startOffset = resumeText.indexOf(proposedQuote);
        if (startOffset < 0) {
            throw invalid("evidence quote was not found verbatim in the resume");
        }
        if (resumeText.indexOf(proposedQuote, startOffset + 1) >= 0) {
            throw invalid("evidence quote occurs more than once in the resume");
        }

        int endOffset = startOffset + proposedQuote.length();
        return new EvidenceReference(proposedQuote, startOffset, endOffset);
    }

    public List<EvidenceReference> resolveAll(String resumeText, List<String> proposedQuotes) {
        if (proposedQuotes == null) {
            throw invalid("evidence quotes must not be null");
        }
        return proposedQuotes.stream()
                .map(quote -> resolve(resumeText, quote))
                .toList();
    }

    private static IllegalArgumentException invalid(String message) {
        return new IllegalArgumentException("Invalid resume evidence: " + message);
    }
}
