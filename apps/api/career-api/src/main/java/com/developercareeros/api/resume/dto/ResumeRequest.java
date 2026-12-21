package com.developercareeros.api.resume.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import jakarta.validation.groups.Default;

public record ResumeRequest(
        @NotBlank @Size(max = 150) String title,
        @NotNull(groups = Update.class) @PositiveOrZero Long expectedVersion
) {
    public interface Update extends Default {}
}
