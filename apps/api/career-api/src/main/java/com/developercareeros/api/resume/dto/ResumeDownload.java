package com.developercareeros.api.resume.dto;

public record ResumeDownload(byte[] content, String filename, String mediaType) {
}

