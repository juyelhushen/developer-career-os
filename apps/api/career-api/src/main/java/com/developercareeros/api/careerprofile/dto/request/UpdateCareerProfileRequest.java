package com.developercareeros.api.careerprofile.dto.request;

import com.developercareeros.api.careerprofile.dto.validation.HttpUrl;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateCareerProfileRequest(
        @NotBlank @Size(max = 120) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @Size(max = 20) String phone,
        @Size(max = 160) String headline,
        @Size(max = 3000) String summary,
        @Size(max = 120) String location,
        @HttpUrl @Size(max = 2048) String linkedinUrl,
        @HttpUrl @Size(max = 2048) String githubUrl,
        @HttpUrl @Size(max = 2048) String portfolioUrl
) {
}
