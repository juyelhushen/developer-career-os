package com.developercareeros.api.application.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import jakarta.validation.groups.Default;
import java.time.Instant;

public record InterviewRequest(
        @NotBlank @Size(max = 150) String roundName,
        @NotBlank @Pattern(regexp = "HR|TECHNICAL|CODING|SYSTEM_DESIGN|MANAGERIAL|BEHAVIORAL|OTHER") String interviewType,
        Instant scheduledAt,
        @NotBlank @Pattern(regexp = "SCHEDULED|COMPLETED|CANCELLED") String status,
        @Size(max = 150) String interviewerName,
        @Size(max = 10000) String notes,
        @Size(max = 10000) String feedback,
        @Size(max = 200) String outcome,
        @NotNull(groups = Update.class) @PositiveOrZero Long expectedVersion
) {
    public interface Update extends Default {}

    @AssertTrue(message = "A scheduled interview requires a scheduled time.")
    public boolean isScheduleValid() {
        return !"SCHEDULED".equals(status) || scheduledAt != null;
    }
}
