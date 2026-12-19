package com.developercareeros.api.careerprofile.repository;

import com.developercareeros.api.careerprofile.entity.CareerProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface CareerProfileRepository extends JpaRepository<CareerProfile, UUID> {

    Optional<CareerProfile> findByUserId(UUID userId);

    boolean existsByUserId(UUID userId);
}
