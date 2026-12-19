package com.developercareeros.api.careerprofile.repository;

import com.developercareeros.api.careerprofile.entity.Education;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface EducationRepository extends JpaRepository<Education, UUID> {

    List<Education> findAllByCareerProfileId(UUID careerProfileId);

    Optional<Education> findByIdAndCareerProfileId(UUID id, UUID careerProfileId);
}
