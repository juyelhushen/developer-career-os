package com.developercareeros.api.careerprofile.dto.response;

import com.developercareeros.api.careerprofile.enums.EmploymentType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record WorkExperienceResponse(
        UUID id,
        String companyName,
        String jobTitle,
        EmploymentType employmentType,
        String location,
        LocalDate startDate,
        LocalDate endDate,
        boolean currentlyWorking,
        String description,
        Instant createdAt,
        Instant updatedAt
) {
}
