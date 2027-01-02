package com.developercareeros.api.resume.dto;

public record ResumePersonalDetails(
        String name,
        String email,
        String phone,
        String location,
        String linkedinUrl,
        String githubUrl
) {}
