package com.developercareeros.api.careerprofile.repository;

import com.developercareeros.api.careerprofile.entity.WorkExperience;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface WorkExperienceRepository extends JpaRepository<WorkExperience, UUID> {

    List<WorkExperience> findAllByCareerProfileId(UUID careerProfileId);

    Optional<WorkExperience> findByIdAndCareerProfileId(UUID id, UUID careerProfileId);
}
