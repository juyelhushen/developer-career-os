package com.developercareeros.api.resume.dto;

public record ResumeEducation(
        String institution,
        String degree,
        String fieldOfStudy,
        String startDate,
        String endDate,
        String sourceText
) {}
