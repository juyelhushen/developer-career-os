package com.developercareeros.api.careerprofile.entity;

import com.developercareeros.api.careerprofile.enums.ExperienceLevel;
import com.developercareeros.api.careerprofile.enums.WorkMode;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "career_preferences")
public class CareerPreference extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "career_profile_id", nullable = false, unique = true)
    private CareerProfile careerProfile;

    @Enumerated(EnumType.STRING)
    @Column(name = "experience_level", length = 30)
    private ExperienceLevel experienceLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "work_mode", length = 20)
    private WorkMode workMode;

    @Column(name = "minimum_salary", precision = 14, scale = 2)
    private BigDecimal minimumSalary;

    @Column(name = "maximum_salary", precision = 14, scale = 2)
    private BigDecimal maximumSalary;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "INR";

    @Column(name = "notice_period_days")
    private Integer noticePeriodDays;

    @OneToMany(mappedBy = "careerPreference", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PreferenceRole> preferredRoles = new ArrayList<>();

    @OneToMany(mappedBy = "careerPreference", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PreferenceLocation> preferredLocations = new ArrayList<>();

    protected CareerPreference() {
    }

    public CareerPreference(CareerProfile careerProfile) {
        setCareerProfile(careerProfile);
    }

    void setCareerProfile(CareerProfile careerProfile) {
        this.careerProfile = careerProfile;
        if (careerProfile != null && careerProfile.getCareerPreference() != this) {
            careerProfile.setCareerPreference(this);
        }
    }

    public void addPreferredRole(PreferenceRole role) {
        preferredRoles.add(role);
        role.setCareerPreference(this);
    }

    public void addPreferredLocation(PreferenceLocation location) {
        preferredLocations.add(location);
        location.setCareerPreference(this);
    }

    public UUID getId() {
        return id;
    }

    public CareerProfile getCareerProfile() {
        return careerProfile;
    }

    public ExperienceLevel getExperienceLevel() {
        return experienceLevel;
    }

    public void setExperienceLevel(ExperienceLevel experienceLevel) {
        this.experienceLevel = experienceLevel;
    }

    public WorkMode getWorkMode() {
        return workMode;
    }

    public void setWorkMode(WorkMode workMode) {
        this.workMode = workMode;
    }

    public BigDecimal getMinimumSalary() {
        return minimumSalary;
    }

    public void setMinimumSalary(BigDecimal minimumSalary) {
        this.minimumSalary = minimumSalary;
    }

    public BigDecimal getMaximumSalary() {
        return maximumSalary;
    }

    public void setMaximumSalary(BigDecimal maximumSalary) {
        this.maximumSalary = maximumSalary;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public Integer getNoticePeriodDays() {
        return noticePeriodDays;
    }

    public void setNoticePeriodDays(Integer noticePeriodDays) {
        this.noticePeriodDays = noticePeriodDays;
    }

    public List<PreferenceRole> getPreferredRoles() {
        return preferredRoles;
    }

    public List<PreferenceLocation> getPreferredLocations() {
        return preferredLocations;
    }
}
