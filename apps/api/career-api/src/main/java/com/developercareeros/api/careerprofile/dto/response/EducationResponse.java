package com.developercareeros.api.careerprofile.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record EducationResponse(
        UUID id,
        String institution,
        String degree,
        String fieldOfStudy,
        String location,
        LocalDate startDate,
        LocalDate endDate,
        String grade,
        String gradeScale,
        Instant createdAt,
        Instant updatedAt
) {
}
