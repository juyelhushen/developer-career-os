package com.developercareeros.api.careerprofile.repository;

import com.developercareeros.api.careerprofile.entity.ProfileSkill;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ProfileSkillRepository extends JpaRepository<ProfileSkill, UUID> {

    List<ProfileSkill> findAllByCareerProfileId(UUID careerProfileId);

    Optional<ProfileSkill> findByIdAndCareerProfileId(UUID id, UUID careerProfileId);

    boolean existsByCareerProfileIdAndNormalizedName(UUID careerProfileId, String normalizedName);

    boolean existsByCareerProfileIdAndNormalizedNameAndIdNot(
            UUID careerProfileId,
            String normalizedName,
            UUID id
    );
}
