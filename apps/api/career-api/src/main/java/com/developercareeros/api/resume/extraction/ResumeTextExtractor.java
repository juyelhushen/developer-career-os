package com.developercareeros.api.resume.extraction;

import com.developercareeros.api.resume.domain.ResumeFileFormat;

public interface ResumeTextExtractor {
    ResumeTextExtraction extract(ResumeFileFormat format, byte[] bytes);
}
