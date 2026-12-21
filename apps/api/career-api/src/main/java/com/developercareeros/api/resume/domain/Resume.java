package com.developercareeros.api.resume.domain;

import com.developercareeros.api.careerprofile.entity.AuditableEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "resumes")
public class Resume extends AuditableEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(name = "active_version_id")
    private UUID activeVersionId;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "archived_at")
    private Instant archivedAt;

    protected Resume() {}

    public Resume(UUID userId, String title) {
        this.userId = userId;
        this.title = title;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getTitle() { return title; }
    public UUID getActiveVersionId() { return activeVersionId; }
    public long getVersion() { return version; }
    public Instant getArchivedAt() { return archivedAt; }
    public void rename(String title) { this.title = title; }
    public void selectVersion(UUID versionId) { this.activeVersionId = versionId; }
    public void archive(Instant now) { if (archivedAt == null) archivedAt = now; }
    public void restore() { archivedAt = null; }
}
