package com.developercareeros.api.resume.domain;

import com.developercareeros.api.careerprofile.entity.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "resume_documents")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ResumeDocument extends AuditableEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12, updatable = false)
    private ResumeKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "lifecycle_state", nullable = false, length = 20)
    private ResumeLifecycleState lifecycleState;

    @Column(name = "retired_at")
    private Instant retiredAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Version
    @Column(nullable = false)
    private long version;

    public ResumeDocument(UUID userId, ResumeKind kind) {
        this.userId = userId;
        this.kind = kind;
        this.lifecycleState = ResumeLifecycleState.STAGED;
    }
}

