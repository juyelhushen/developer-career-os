package com.developercareeros.api.ai.resume;

import java.io.Serializable;

public record EvidenceReference(
        String quote,
        int startOffset,
        int endOffset
) implements Serializable {}
