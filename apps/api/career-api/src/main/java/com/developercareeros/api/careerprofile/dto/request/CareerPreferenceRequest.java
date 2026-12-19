package com.developercareeros.api.careerprofile.dto.request;

import com.developercareeros.api.careerprofile.dto.validation.UniqueNormalizedElements;
import com.developercareeros.api.careerprofile.dto.validation.ValidSalaryRange;
import com.developercareeros.api.careerprofile.enums.ExperienceLevel;
import com.developercareeros.api.careerprofile.enums.WorkMode;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@ValidSalaryRange
public record CareerPreferenceRequest(
        ExperienceLevel experienceLevel,
        WorkMode workMode,
        @DecimalMin("0.00") BigDecimal minimumSalary,
        @DecimalMin("0.00") BigDecimal maximumSalary,
        @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
        @PositiveOrZero Integer noticePeriodDays,
        @Size(max = 20) @UniqueNormalizedElements
        List<@NotBlank @Size(max = 120) String> targetRoles,
        @Size(max = 20) @UniqueNormalizedElements
        List<@NotBlank @Size(max = 120) String> preferredLocations
) {

    public CareerPreferenceRequest {
        currency = currency == null ? "INR" : currency;
        targetRoles = targetRoles == null ? null : Collections.unmodifiableList(new ArrayList<>(targetRoles));
        preferredLocations = preferredLocations == null
                ? null
                : Collections.unmodifiableList(new ArrayList<>(preferredLocations));
    }
}
