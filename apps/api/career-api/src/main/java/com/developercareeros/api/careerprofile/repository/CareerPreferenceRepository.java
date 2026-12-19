package com.developercareeros.api.careerprofile.repository;

import com.developercareeros.api.careerprofile.entity.CareerPreference;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface CareerPreferenceRepository extends JpaRepository<CareerPreference, UUID> {

    Optional<CareerPreference> findByCareerProfileId(UUID careerProfileId);
}
