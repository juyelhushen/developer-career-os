package com.developercareeros.api.resume.extraction;

import com.developercareeros.api.resume.dto.ResumeTextSection;

import java.util.List;

public record ResumeTextExtraction(
        String rawText,
        List<ResumeTextSection> sections,
        int pageOrParagraphCount
) {
    public ResumeTextExtraction {
        sections = sections == null ? List.of() : List.copyOf(sections);
    }
}
