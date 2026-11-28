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
     * Attempts that were actually started for a level by a student. Excludes unstarted
     * placeholder attempts (CREATED, ELIGIBLE).
     */
    @Query("SELECT COUNT(a) FROM AssessmentAttempt a " +
           "WHERE a.assessment.level.levelId = :levelId " +
           "AND a.student.userId = :userId " +
           "AND a.status NOT IN :excludedStatuses")
    long countByLevelAndStudentAndStatusNotIn(
            @Param("levelId") Long levelId,
            @Param("userId") Integer userId,
            @Param("excludedStatuses") Collection<AssessmentAttempt.AttemptStatus> excludedStatuses);

    /**
     * Attempts that were actually STARTED on a given booking. Used by the missed-slot
     * cooldown resolver: an EXPIRED booking only counts as a no-show when the student
     * never entered the exam (no PRESENT attendance row and no attempt past CREATED).
     */
    long countByBooking_BookingIdAndStatusIn(
            Long bookingId, Collection<AssessmentAttempt.AttemptStatus> statuses);

    /**
     * Every attempt row bound to one booking (V045 booking_id). A booking creates at
     * most one attempt row at book time, but the exam-start lazy claim can add a fresh
     * attempt on the SAME booking after a terminal one — cancel/remove need the full
     * set to decide refund and deletion safely.
     */
    List<AssessmentAttempt> findByBooking_BookingId(Long bookingId);

    /** True when any attempt points at this one as its parent (reattempt chain). */
    boolean existsByParentAttempt_AttemptId(Long attemptId);

    /**
     * Every attempt on an assessment, grouped student-by-student with each student's
     * LATEST attempt first. Used by the booked-students view to keep rendering a
     * student's exam window even after the booking-slot retention sweep (V065) or a
     * delete cascade has removed the student_bookings row.
     */
    @Query("SELECT a FROM AssessmentAttempt a " +
            "WHERE a.assessment.assessmentId = :assessmentId " +
            "ORDER BY a.student.id ASC, a.attemptNumber DESC")
    List<AssessmentAttempt> findForAssessmentLatestPerStudent(@Param("assessmentId") Long assessmentId);

    /**
     * Same shape as {@link #findForAssessmentLatestPerStudent}, addressed at a whole set of
     * assessments in ONE query. The Live Monitoring "Slot Booked Students" view lists every
     * assessment the caller may see, so a per-assessment query would be an N+1 scan; the
     * caller de-duplicates to one row per (assessment, student) itself.
     */
    @Query("SELECT a FROM AssessmentAttempt a " +
            "WHERE a.assessment.id IN :assessmentIds " +
            "ORDER BY a.assessment.id ASC, a.student.id ASC, a.attemptNumber DESC")
    List<AssessmentAttempt> findLatestPerStudentForAssessments(
            @Param("assessmentIds") Collection<Long> assessmentIds);


    /**
     * Bulk delete every attempt of an assessment. Only safe AFTER every NO ACTION child
     * referencing the attempts (time_extensions, submissions, execution_jobs, results) has
     * already been removed; the assessment row itself is still cascade-covered by the DB.
     */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM AssessmentAttempt a WHERE a.assessment.assessmentId = :assessmentId")
    void deleteByAssessment_AssessmentId(@Param("assessmentId") Long assessmentId);

    /**
     * Deletes every attempt of a student.
     *
     * <p>Needed by the admin user delete: assessment_attempts.student_id points
     * at users(user_id) with NO ACTION, so a student who has any attempt could
     * not be deleted at all.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM AssessmentAttempt a WHERE a.student.userId = :studentId")
    void deleteByStudent_UserId(@Param("studentId") Integer studentId);

    /** Student-scoped mirror of {@link #clearResultBackPointerByAssessmentId(Long)}. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE AssessmentAttempt a SET a.result = null WHERE a.student.userId = :studentId")
    int clearResultBackPointerByStudentId(@Param("studentId") Integer studentId);

    /**
     * Detaches retake chain links before the attempts themselves are deleted.
     *
     * <p>{@code assessment_attempts.parent_attempt_id} is a self-referencing FK with no
     * cascade. A single bulk {@code DELETE ... WHERE student_id = ?} removes both the
     * parent and its retakes, but InnoDB evaluates the constraint row by row and can
     * refuse the statement if a child is checked before it disappears. Clearing the
     * back-pointer first makes the delete order-independent.</p>
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE AssessmentAttempt a SET a.parentAttempt = null WHERE a.student.userId = :studentId")
    int clearParentPointerByStudentId(@Param("studentId") Integer studentId);

    /**
     * Clears the attempt -> result back-pointer for every attempt of an assessment.
     *
     * <p>assessment_results.attempt_id and assessment_attempts.result_id point at
     * each other, so the pair cannot be deleted in either order while the
     * constraints are NO ACTION. The delete sites break the cycle by clearing
     * both pointers first (V083 makes the database do it as ON DELETE SET NULL).
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE AssessmentAttempt a SET a.result = null WHERE a.assessment.assessmentId = :assessmentId")
    int clearResultBackPointerByAssessmentId(@Param("assessmentId") Long assessmentId);

    /** Clears the attempt -> result back-pointer for one student's attempts. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE AssessmentAttempt a SET a.result = null WHERE a.assessment.assessmentId = :assessmentId AND a.student.userId = :studentId")
    int clearResultBackPointerByAssessmentIdAndStudentId(
            @Param("assessmentId") Long assessmentId, @Param("studentId") Integer studentId);

    /**
     * Bulk delete every attempt of every assessment in a course (course-delete cascade).
     * Same NO ACTION caveat as {@link #deleteByAssessment_AssessmentId(Long)} — callers
     * must remove the result rows first (results.attempt_id references the attempts).
     */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM AssessmentAttempt a WHERE a.assessment.course.courseId = :courseId")
    void deleteByAssessment_Course_CourseId(@Param("courseId") Integer courseId);

    /**
     * Detaches retake chain links for one assessment before its attempts are deleted.
     * See {@link #clearParentPointerByStudentId(Integer)}: the self-referencing
     * {@code parent_attempt_id} key has no cascade, so a bulk delete of a whole attempt
     * tree relies on the pointer being cleared first.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE AssessmentAttempt a SET a.parentAttempt = null WHERE a.assessment.assessmentId = :assessmentId")
    int clearParentPointerByAssessmentId(@Param("assessmentId") Long assessmentId);

    /** Course-scoped mirror of {@link #clearParentPointerByAssessmentId(Long)}. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE AssessmentAttempt a SET a.parentAttempt = null WHERE a.assessment.course.courseId = :courseId")
    int clearParentPointerByCourseId(@Param("courseId") Integer courseId);

    /** Course-scoped mirror of {@link #clearResultBackPointerByAssessmentId(Long)}. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE AssessmentAttempt a SET a.result = null WHERE a.assessment.course.courseId = :courseId")
    int clearResultBackPointerByCourseId(@Param("courseId") Integer courseId);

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