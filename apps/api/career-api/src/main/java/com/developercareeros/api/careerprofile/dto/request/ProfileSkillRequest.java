package com.developercareeros.api.careerprofile.dto.request;

import com.developercareeros.api.careerprofile.enums.ProficiencyLevel;
import com.developercareeros.api.careerprofile.enums.SkillCategory;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ProfileSkillRequest(
        @NotBlank @Size(max = 80) String name,
        @NotNull SkillCategory category,
        @NotNull ProficiencyLevel proficiency,
        @DecimalMin("0.00") @DecimalMax("60.00") BigDecimal yearsOfExperience
) {
}
