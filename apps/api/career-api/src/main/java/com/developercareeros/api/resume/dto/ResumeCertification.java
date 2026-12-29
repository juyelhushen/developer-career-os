package com.developercareeros.api.resume.dto;

public record ResumeCertification(
        String name,
        String issuer,
        String date,
        String sourceText
) {}
