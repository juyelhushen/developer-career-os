package com.developercareeros.api.application.domain.entity;

import com.developercareeros.api.application.domain.enums.InterviewStatus;
import com.developercareeros.api.application.domain.enums.InterviewType;
import com.developercareeros.api.careerprofile.entity.AuditableEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "interview_rounds")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InterviewRound extends AuditableEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false, updatable = false)
    private JobApplication application;

    @Setter
    @Column(name = "round_name", nullable = false, length = 150)
    private String roundName;

    @Setter
    @Enumerated(EnumType.STRING)
    @Column(name = "interview_type", nullable = false, length = 30)
    private InterviewType interviewType;

    @Setter
    @Column(name = "scheduled_at")
    private Instant scheduledAt;

    @Setter
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InterviewStatus status;

    @Setter
    @Column(name = "interviewer_name", length = 150)
    private String interviewerName;

    @Setter
    @Column(length = 10000)
    private String notes;

    @Setter
    @Column(length = 10000)
    private String feedback;

    @Setter
    @Column(length = 200)
    private String outcome;

    @Version
    @Column(nullable = false)
    private long version;

    public InterviewRound(JobApplication application, String roundName, InterviewType interviewType,
                          InterviewStatus status, Instant scheduledAt) {
        this.application = application;
        this.roundName = roundName;
        this.interviewType = interviewType;
        this.status = status;
        this.scheduledAt = scheduledAt;
    }
}
