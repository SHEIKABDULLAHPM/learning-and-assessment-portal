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

    /**
     * Detaches every attempt from a set of booking rows by nulling the FK, WITHOUT
     * touching the attempt itself.
     *
     * <p>{@code assessment_attempts.booking_id} references
     * {@code student_bookings.booking_id} with a NO ACTION delete rule, so a booking
     * that an attempt still points at cannot be deleted — the delete raises a foreign
     * key violation and rolls back the whole cleanup transaction. That is why expired
     * bookings used to accumulate and linger in the Instructor "Slot Booked Students"
     * view.
     *
     * <p>The booking is the TRANSIENT lifecycle record; the attempt is the PERMANENT
     * execution record. An attempt keeps its own {@code startedAt}, {@code submittedAt}
     * and {@code completedAt} and its slot window snapshot, so clearing this pointer
     * loses no history: the attempt, its result, submissions and proctoring records all
     * remain and stay fully reportable.
     *
     * <p>Native rather than JPQL on purpose: JPQL forbids an association dereference
     * ({@code a.booking.bookingId}) in a bulk UPDATE's WHERE clause, and the subquery
     * workaround trips the same validation, so the query failed at context startup.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE assessment_attempts SET booking_id = NULL "
            + "WHERE booking_id IN (:bookingIds)", nativeQuery = true)
    int detachFromBookings(@Param("bookingIds") Collection<Long> bookingIds);

    /**
     * Same detach, addressed by slot. Used by the slot/booking retention sweep, which
     * knows the slot ids rather than the individual booking ids.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE assessment_attempts SET booking_id = NULL "
            + "WHERE booking_id IN (SELECT booking_id FROM student_bookings WHERE slot_id IN (:slotIds))",
            nativeQuery = true)
    int detachFromSlots(@Param("slotIds") Collection<Long> slotIds);
}