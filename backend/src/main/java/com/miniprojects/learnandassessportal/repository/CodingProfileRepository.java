package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.CodingProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import jakarta.transaction.Transactional;
import java.util.Optional;

public interface CodingProfileRepository extends JpaRepository<CodingProfile, Long> {
    Optional<CodingProfile> findByUser_UserId(Integer userId);
    @Transactional void deleteByUser_UserId(Integer userId);
}
