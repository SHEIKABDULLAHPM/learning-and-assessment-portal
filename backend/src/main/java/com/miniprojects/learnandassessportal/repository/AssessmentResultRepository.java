<<<<<<< Updated upstream
package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentResult;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AssessmentResultRepository extends JpaRepository<AssessmentResult, Long> {
    Optional<AssessmentResult> findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(Long assessmentId, Integer userId);
    List<AssessmentResult> findByStudent_UserIdOrderByCompletedAtDesc(Integer userId);
    List<AssessmentResult> findByAssessment_AssessmentIdOrderByPercentageDesc(Long assessmentId);
    List<AssessmentResult> findByAssessment_AssessmentIdAndCodeReviewEligibleTrueOrderByPercentageDesc(Long assessmentId);
    List<AssessmentResult> findByAssessment_Instructor_EmailOrderByCompletedAtDesc(String instructorEmail);
    long countByAssessment_AssessmentIdAndStudent_UserId(Long assessmentId, Integer userId);
    List<AssessmentResult> findByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(Long assessmentId, Integer userId);
    void deleteByAssessment_Course_CourseId(Integer courseId);
}
=======
package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentResult;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AssessmentResultRepository extends JpaRepository<AssessmentResult, Long> {
    Optional<AssessmentResult> findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(Long assessmentId, Integer userId);
    List<AssessmentResult> findByStudent_UserIdOrderByCompletedAtDesc(Integer userId);
    List<AssessmentResult> findByAssessment_AssessmentIdOrderByPercentageDesc(Long assessmentId);
    List<AssessmentResult> findByAssessment_AssessmentIdAndCodeReviewEligibleTrueOrderByPercentageDesc(Long assessmentId);
    List<AssessmentResult> findByAssessment_Instructor_EmailOrderByCompletedAtDesc(String instructorEmail);
    long countByAssessment_AssessmentIdAndStudent_UserId(Long assessmentId, Integer userId);
    List<AssessmentResult> findByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(Long assessmentId, Integer userId);
    void deleteByAssessment_Course_CourseId(Integer courseId);
}
>>>>>>> Stashed changes
