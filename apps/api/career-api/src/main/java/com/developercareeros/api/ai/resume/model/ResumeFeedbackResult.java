package com.developercareeros.api.ai.resume.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record ResumeFeedbackResult(
        List<FeedbackItem> recommendations,
        String overallAssessment
) implements Serializable {

    public ResumeFeedbackResult {
        recommendations = recommendations == null
                ? null
                : Collections.unmodifiableList(new ArrayList<>(recommendations));
    }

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
