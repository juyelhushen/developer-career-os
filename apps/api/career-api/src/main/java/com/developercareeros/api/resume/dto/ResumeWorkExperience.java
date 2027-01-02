package com.developercareeros.api.resume.dto;

public record ResumeWorkExperience(
        String company,
        String title,
        String startDate,
        String endDate,
        String description,
        String sourceText
) {}
