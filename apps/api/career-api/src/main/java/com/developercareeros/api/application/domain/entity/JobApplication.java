package com.developercareeros.api.application.domain.entity;

import com.developercareeros.api.application.domain.enums.ApplicationStatus;
import com.developercareeros.api.careerprofile.entity.AuditableEntity;
import com.developercareeros.api.careerprofile.enums.EmploymentType;
import com.developercareeros.api.careerprofile.enums.WorkMode;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "job_applications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class JobApplication extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Setter
    @Column(name = "company_name", nullable = false, length = 150)
    private String companyName;

    @Setter
    @Column(name = "job_title", nullable = false, length = 150)
    private String jobTitle;

    @Setter
    @Column(length = 20000)
    private String description;

    @Setter
    @Column(name = "job_url", length = 2048)
    private String jobUrl;

    @Setter
    @Column(length = 120)
    private String location;

    @Setter
    @Enumerated(EnumType.STRING)
    @Column(name = "work_mode", length = 20)
    private WorkMode workMode;

    @Setter
    @Enumerated(EnumType.STRING)
    @Column(name = "employment_type", length = 30)
    private EmploymentType employmentType;

    @Setter
    @Column(name = "minimum_salary", precision = 14, scale = 2)
    private BigDecimal minimumSalary;

    @Setter
    @Column(name = "maximum_salary", precision = 14, scale = 2)
    private BigDecimal maximumSalary;

    @Setter
    @Column(nullable = false, length = 3)
    private String currency = "INR";

    @Setter
    @Column(length = 200)
    private String source;

    @Setter
    @Column(name = "posted_date")
    private LocalDate postedDate;

    @Setter
    @Enumerated(EnumType.STRING)
    @Column(name = "application_status", nullable = false, length = 30)
    private ApplicationStatus applicationStatus = ApplicationStatus.SAVED;

    @Setter
    @Column(name = "applied_date")
    private LocalDate appliedDate;

    @Setter
    @Column(length = 10000)
    private String notes;

    @Version
    @Column(nullable = false)
    private long version;

    @Setter
    @Column(name = "archived_at")
    private Instant archivedAt;

    public JobApplication(UUID userId, String companyName, String jobTitle) {
        this.userId = userId;
        this.companyName = companyName;
        this.jobTitle = jobTitle;
    }
}
