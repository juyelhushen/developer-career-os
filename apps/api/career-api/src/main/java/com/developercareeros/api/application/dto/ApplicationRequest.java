package com.developercareeros.api.application.dto;

import com.developercareeros.api.careerprofile.dto.validation.HttpUrl;
import com.developercareeros.api.careerprofile.enums.EmploymentType;
import com.developercareeros.api.careerprofile.enums.WorkMode;
import jakarta.validation.constraints.*;
import jakarta.validation.groups.Default;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;

public record ApplicationRequest(
        @NotBlank @Size(max = 150) String companyName,
        @NotBlank @Size(max = 150) String jobTitle,
        @Size(max = 20000) String description,
        @Size(max = 2048) @HttpUrl String jobUrl,
        @Size(max = 120) String location,
        WorkMode workMode,
        EmploymentType employmentType,
        @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal minimumSalary,
        @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal maximumSalary,
        @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
        @Size(max = 200) String source,
        LocalDate postedDate,
        LocalDate appliedDate,
        @Size(max = 10000) String notes,
        @NotNull(groups = Update.class) @PositiveOrZero Long expectedVersion
) {
    public interface Update extends Default {}

    public ApplicationRequest {
        currency = currency == null ? "INR" : currency;
    }

    @AssertTrue(message = "Maximum salary must be greater than or equal to minimum salary.")
    public boolean isSalaryRangeValid() {
        return minimumSalary == null || maximumSalary == null || minimumSalary.compareTo(maximumSalary) <= 0;
    }

    @AssertTrue(message = "Job URL must use a valid HTTP(S) port.")
    public boolean isJobUrlPortValid() {
        if (jobUrl == null || jobUrl.isBlank()) return true;
        try {
            int port = URI.create(jobUrl.trim()).getPort();
            return port <= 65535;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
