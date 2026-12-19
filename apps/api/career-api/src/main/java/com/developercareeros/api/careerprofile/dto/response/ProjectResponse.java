package com.developercareeros.api.careerprofile.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ProjectResponse(
        UUID id,
        String name,
        String description,
        String role,
        String repositoryUrl,
        String projectUrl,
        LocalDate startDate,
        LocalDate endDate,
        List<String> technologies,
        Instant createdAt,
        Instant updatedAt
) {

    public ProjectResponse {
        technologies = technologies == null ? List.of() : List.copyOf(technologies);
    }
}
