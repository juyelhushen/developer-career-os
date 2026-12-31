package com.developercareeros.api.ai.resume.model;

import java.io.Serializable;
import java.util.List;

public record ResumeFeedbackResult(
        List<FeedbackItem> recommendations,
        String overallAssessment
) implements Serializable {

    public record FeedbackItem(
            String section,
            String issue,
            String recommendation,
            Priority  priority
    ) implements Serializable {
    }

    public enum Priority {
        HIGH,
        MEDIUM,
        LOW
    }
}
