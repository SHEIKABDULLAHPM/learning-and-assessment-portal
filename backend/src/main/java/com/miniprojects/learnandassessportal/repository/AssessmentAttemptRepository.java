package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AssessmentAttemptRepository extends JpaRepository<AssessmentAttempt, Long> {

    Optional<AssessmentAttempt> findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
            Long assessmentId, Integer userId);

    List<AssessmentAttempt> findByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
            Long assessmentId, Integer userId);

    List<AssessmentAttempt> findByAssessment_AssessmentIdAndStudent_UserIdAndStatusInOrderByAttemptNumberDesc(
            Long assessmentId, Integer userId, Collection<AssessmentAttempt.AttemptStatus> statuses);

    Optional<AssessmentAttempt> findTopByAssessment_AssessmentIdAndStudent_UserIdAndStatusInOrderByAttemptNumberDesc(
            Long assessmentId, Integer userId, Collection<AssessmentAttempt.AttemptStatus> statuses);

    Optional<AssessmentAttempt> findByAssessment_AssessmentIdAndStudent_UserIdAndAttemptNumber(
            Long assessmentId, Integer userId, Integer attemptNumber);

    boolean existsByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
            Long assessmentId, Integer userId, Collection<AssessmentAttempt.AttemptStatus> statuses);

    long countByAssessment_AssessmentIdAndStudent_UserId(Long assessmentId, Integer userId);

    long countByAssessment_AssessmentIdAndStudent_UserIdAndStatus(
            Long assessmentId, Integer userId, AssessmentAttempt.AttemptStatus status);

    long countByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
            Long assessmentId, Integer userId, Collection<AssessmentAttempt.AttemptStatus> statuses);

    /**
     * Every attempt on an assessment, grouped student-by-student with each student's
     * LATEST attempt first. Used by the booked-students view to keep rendering a
     * student's exam window even after the booking-slot retention sweep (V065) or a
     * delete cascade has removed the student_bookings row.
     */
    @Query("SELECT a FROM AssessmentAttempt a " +
            "WHERE a.assessment.id = :assessmentId " +
            "ORDER BY a.student.id ASC, a.attemptNumber DESC")
    List<AssessmentAttempt> findForAssessmentLatestPerStudent(@Param("assessmentId") Long assessmentId);


    /**
     * Bulk delete every attempt of an assessment. Only safe AFTER every NO ACTION child
     * referencing the attempts (time_extensions, submissions, execution_jobs, results) has
     * already been removed; the assessment row itself is still cascade-covered by the DB.
     */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM AssessmentAttempt a WHERE a.assessment.id = :assessmentId")
    void deleteByAssessment_AssessmentId(@Param("assessmentId") Long assessmentId);

    /**
     * Bulk delete every attempt of every assessment in a course (course-delete cascade).
     * Same NO ACTION caveat as {@link #deleteByAssessment_AssessmentId(Long)} — callers
     * must remove the result rows first (results.attempt_id references the attempts).
     */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM AssessmentAttempt a WHERE a.assessment.course.courseId = :courseId")
    void deleteByAssessment_Course_CourseId(@Param("courseId") Integer courseId);
}