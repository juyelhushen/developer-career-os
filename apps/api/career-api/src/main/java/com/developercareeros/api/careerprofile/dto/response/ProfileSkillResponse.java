package com.developercareeros.api.careerprofile.dto.response;

import com.developercareeros.api.careerprofile.enums.ProficiencyLevel;
import com.developercareeros.api.careerprofile.enums.SkillCategory;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ProfileSkillResponse(
        UUID id,
        String name,
        SkillCategory category,
        ProficiencyLevel proficiency,
        BigDecimal yearsOfExperience,
        Instant createdAt,
        Instant updatedAt
) {
}
