package com.developercareeros.api.resume.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record ResumeExtractionUpdateRequest(
        @NotNull @PositiveOrZero Long expectedVersion,
        @NotNull Boolean confirmed,
        @NotNull @Valid ResumeStructuredContent structuredContent
) {}
