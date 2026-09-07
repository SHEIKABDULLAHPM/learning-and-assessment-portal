package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.ProctoringPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ProctoringPolicyRepository extends JpaRepository<ProctoringPolicy, Long> {
    Optional<ProctoringPolicy> findByAssessment_AssessmentId(Long assessmentId);
    void deleteByAssessment_Course_CourseId(Integer courseId);
    void deleteByAssessment_AssessmentId(Long assessmentId);
}