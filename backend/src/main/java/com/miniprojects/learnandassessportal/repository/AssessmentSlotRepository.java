package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentSlot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AssessmentSlotRepository extends JpaRepository<AssessmentSlot, Long> {
    List<AssessmentSlot> findByStudent_UserIdOrderByBookedAtDesc(Integer userId);
    List<AssessmentSlot> findByAssessment_AssessmentIdOrderByBookedAtDesc(Long assessmentId);
    Optional<AssessmentSlot> findByAssessment_AssessmentIdAndStudent_UserId(Long assessmentId, Integer userId);
    boolean existsByAssessment_AssessmentIdAndStudent_UserId(Long assessmentId, Integer userId);
}
