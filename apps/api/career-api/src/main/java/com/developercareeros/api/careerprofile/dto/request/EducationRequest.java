package com.developercareeros.api.careerprofile.dto.request;

import com.developercareeros.api.careerprofile.dto.validation.ValidDateRange;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

@ValidDateRange
public record EducationRequest(
        @NotBlank @Size(max = 200) String institution,
        @NotBlank @Size(max = 120) String degree,
        @Size(max = 150) String fieldOfStudy,
        @Size(max = 120) String location,
        LocalDate startDate,
        LocalDate endDate,
        @Size(max = 30) String grade,
        @Size(max = 30) String gradeScale
) {
}
