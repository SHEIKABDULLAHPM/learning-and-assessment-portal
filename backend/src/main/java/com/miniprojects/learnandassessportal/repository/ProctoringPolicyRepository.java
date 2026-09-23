package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.ProctoringPolicy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ProctoringPolicyRepository extends JpaRepository<ProctoringPolicy, Long> {
    Optional<ProctoringPolicy> findByAssessment_AssessmentId(Long assessmentId);
    void deleteByAssessment_Course_CourseId(Integer courseId);
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM ProctoringPolicy p WHERE p.assessment.id = :assessmentId")
    void deleteByAssessment_AssessmentId(@Param("assessmentId") Long assessmentId);
}