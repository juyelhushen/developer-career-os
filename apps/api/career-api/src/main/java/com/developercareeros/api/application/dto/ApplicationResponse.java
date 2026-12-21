package com.developercareeros.api.application.dto;

import com.developercareeros.api.application.domain.enums.ApplicationStatus;
import com.developercareeros.api.careerprofile.enums.EmploymentType;
import com.developercareeros.api.careerprofile.enums.WorkMode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record ApplicationResponse(
        UUID id, String companyName, String jobTitle, String description, String jobUrl,
        String location, WorkMode workMode, EmploymentType employmentType,
        BigDecimal minimumSalary, BigDecimal maximumSalary, String currency, String source,
        LocalDate postedDate, ApplicationStatus applicationStatus, LocalDate appliedDate,
        String notes, long version, Instant createdAt, Instant updatedAt, Instant archivedAt
) {}
