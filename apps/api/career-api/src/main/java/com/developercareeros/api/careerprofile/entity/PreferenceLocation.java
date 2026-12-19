package com.developercareeros.api.careerprofile.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "preference_locations")
public class PreferenceLocation extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "career_preference_id", nullable = false)
    private CareerPreference careerPreference;

    @Column(name = "location", nullable = false, length = 120)
    private String location;

    protected PreferenceLocation() {
    }

    public PreferenceLocation(CareerPreference careerPreference, String location) {
        this.careerPreference = careerPreference;
        this.location = location;
    }

    void setCareerPreference(CareerPreference careerPreference) {
        this.careerPreference = careerPreference;
    }

    public UUID getId() {
        return id;
    }

    public CareerPreference getCareerPreference() {
        return careerPreference;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }
}
