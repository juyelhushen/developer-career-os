package com.developercareeros.api.application.dto;

import com.developercareeros.api.application.domain.enums.ApplicationStatus;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record ApplicationStatusRequest(
        @NotBlank String status,
        @NotNull @PositiveOrZero Long expectedVersion,
        @Size(max = 2000) String note
) {
    @AssertTrue(message = "Status must be a supported application status.")
    public boolean isStatusValid() {
        if (status == null) return true;
        try {
            ApplicationStatus.valueOf(status);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
