package com.developercareeros.api.careerprofile.dto.request;

import com.developercareeros.api.careerprofile.dto.validation.ValidEmploymentDates;
import com.developercareeros.api.careerprofile.enums.EmploymentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

@ValidEmploymentDates
public record WorkExperienceRequest(
        @NotBlank @Size(max = 150) String companyName,
        @NotBlank @Size(max = 150) String jobTitle,
        EmploymentType employmentType,
        @Size(max = 120) String location,
        @NotNull @PastOrPresent LocalDate startDate,
        LocalDate endDate,
        boolean currentlyWorking,
        String description
) {
}
