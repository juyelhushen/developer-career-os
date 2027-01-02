package com.developercareeros.api.resume.dto;

import java.io.Serializable;

public record ResumeCertification(
        String name,
        String issuer,
        String date,
        String sourceText
) implements Serializable {}
