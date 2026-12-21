package com.developercareeros.api.resume.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.UUID;

public record SelectResumeVersionRequest(
        @NotNull UUID versionId,
        @NotNull @PositiveOrZero Long expectedVersion
) {}
