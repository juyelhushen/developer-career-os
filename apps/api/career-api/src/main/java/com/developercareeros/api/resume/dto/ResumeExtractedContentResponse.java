package com.developercareeros.api.resume.dto;

import java.util.List;

public record ResumeExtractedContentResponse(
        ResumeExtractionResponse extraction,
        String rawText,
        List<ResumeTextSection> textSections,
        ResumeStructuredContent structuredContent
) {}
