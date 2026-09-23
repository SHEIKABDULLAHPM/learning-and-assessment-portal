package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
    void deleteByAssessment_AssessmentIdAndStudent_UserId(Long assessmentId, Integer userId);
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM AssessmentResult r WHERE r.assessment.id = :assessmentId")
    void deleteByAssessment_AssessmentId(@Param("assessmentId") Long assessmentId);
    void deleteByAssessment_Course_CourseId(Integer courseId);
    void deleteByStudent_UserId(Integer userId);

    /** One grouped query instead of a per-student count (N+1) when building slot lists. */
    @Query("select r.student.userId as userId, count(r) as cnt "
            + "from AssessmentResult r where r.assessment.assessmentId = :assessmentId "
            + "group by r.student.userId")
    List<Object[]> countByStudentForAssessment(@Param("assessmentId") Long assessmentId);
}
