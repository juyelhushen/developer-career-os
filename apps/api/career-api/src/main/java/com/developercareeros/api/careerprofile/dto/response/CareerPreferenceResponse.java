package com.developercareeros.api.careerprofile.dto.response;

import com.developercareeros.api.careerprofile.enums.ExperienceLevel;
import com.developercareeros.api.careerprofile.enums.WorkMode;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CareerPreferenceResponse(
        UUID id,
        ExperienceLevel experienceLevel,
        WorkMode workMode,
        BigDecimal minimumSalary,
        BigDecimal maximumSalary,
        String currency,
        Integer noticePeriodDays,
        List<String> targetRoles,
        List<String> preferredLocations,
        Instant createdAt,
        Instant updatedAt
) {

    public CareerPreferenceResponse {
        targetRoles = targetRoles == null ? List.of() : List.copyOf(targetRoles);
        preferredLocations = preferredLocations == null ? List.of() : List.copyOf(preferredLocations);
    }
}
