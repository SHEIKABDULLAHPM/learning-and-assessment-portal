package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.TimeExtension;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TimeExtensionRepository extends JpaRepository<TimeExtension, Long> {

    Optional<TimeExtension> findTopByAttempt_AttemptIdOrderByGrantedAtDesc(Long attemptId);

    List<TimeExtension> findByAttempt_AttemptIdOrderByGrantedAtDesc(Long attemptId);
}