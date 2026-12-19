package com.developercareeros.api.careerprofile.dto.request;

import com.developercareeros.api.careerprofile.dto.validation.HttpUrl;
import com.developercareeros.api.careerprofile.dto.validation.UniqueNormalizedElements;
import com.developercareeros.api.careerprofile.dto.validation.ValidDateRange;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@ValidDateRange
public record ProjectRequest(
        @NotBlank @Size(max = 150) String name,
        @NotBlank String description,
        @Size(max = 120) String role,
        @HttpUrl @Size(max = 2048) String repositoryUrl,
        @HttpUrl @Size(max = 2048) String projectUrl,
        LocalDate startDate,
        LocalDate endDate,
        @Size(max = 30) @UniqueNormalizedElements
        List<@NotBlank @Size(max = 80) String> technologies
) {

    public ProjectRequest {
        technologies = technologies == null ? null : Collections.unmodifiableList(new ArrayList<>(technologies));
    }
}
