package com.smartfood.repository;

import com.smartfood.model.NgoProfile;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NgoProfileRepository extends JpaRepository<NgoProfile, Long> {
    Optional<NgoProfile> findByUserId(Long userId);

    boolean existsByUserId(Long userId);

    boolean existsByRegistrationNo(String registrationNo);

    void deleteByUserId(Long userId);
}
