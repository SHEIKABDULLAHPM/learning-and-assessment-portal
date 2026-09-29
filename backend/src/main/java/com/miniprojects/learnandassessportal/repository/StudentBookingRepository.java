package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.StudentBooking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Bookings are the TRANSIENT half of a student's exam; {@code assessment_attempts} is
 * the permanent half. Do not confuse deleting a booking with deleting the exam.
 *
 * <p>A booking row is expected to disappear while the student's history must survive:</p>
 * <ul>
 *   <li>the V065 retention sweep deletes expired {@code booking_slots} and their bookings
 *       ({@link #deleteBySlot_SlotId});</li>
 *   <li>assessment / course delete cascades remove the remaining bookings
 *       ({@link #deleteByAssessment_AssessmentId});</li>
 *   <li>{@link #deleteByStudent_UserId} runs when a user is deleted.</li>
 * </ul>
 *
 * <p>None of these touch {@code assessment_attempts}, which has no booking FK — the
 * graded attempt, its result, submissions and status history are the student's permanent
 * record. Consequently every historical read that used to depend on a surviving booking
 * (report timeline, booked-students list) now resolves the window from the attempt
 * snapshot instead, and must treat these booking queries as a legacy fallback only:
 * see {@code AssessmentService.resolveAttemptSlotWindow} and
 * {@link #findByStudent_UserIdAndAssessment_AssessmentIdOrderByBookedAtDesc}, which is
 * consulted solely for attempts that predate the V066 {@code slot_start_at} snapshot.</p>
 */
public interface StudentBookingRepository extends JpaRepository<StudentBooking, Long> {

    /** Active bookings for a student on a specific assessment. */
    List<StudentBooking> findByStudent_UserIdAndAssessment_AssessmentIdAndStatusIn(
            Integer userId, Long assessmentId, Collection<StudentBooking.BookingStatus> statuses);

    /** Check if student has any active booking for an assessment. */
    boolean existsByStudent_UserIdAndAssessment_AssessmentIdAndStatusIn(
            Integer userId, Long assessmentId, Collection<StudentBooking.BookingStatus> statuses);

    /** Find the student's latest booking for an assessment. */
    Optional<StudentBooking> findTopByStudent_UserIdAndAssessment_AssessmentIdOrderByBookedAtDesc(
            Integer userId, Long assessmentId);

    /**
     * All of a student's bookings for an assessment, newest first. Used to match a
     * historical attempt to the booking that produced it (see
     * {@code AssessmentService.findBookingForAttempt}) instead of assuming the
     * newest booking belongs to that attempt.
     */
    List<StudentBooking> findByStudent_UserIdAndAssessment_AssessmentIdOrderByBookedAtDesc(
            Integer userId, Long assessmentId);

    /** Count active bookings for a specific booking slot. */
    long countBySlot_SlotIdAndStatusIn(Long slotId, Collection<StudentBooking.BookingStatus> statuses);

    /** All bookings for an assessment (any status). */
    List<StudentBooking> findByAssessment_AssessmentIdOrderByBookedAtDesc(Long assessmentId);

    /**
     * Bookings for an assessment restricted to the ACTIVE lifecycle statuses.
     *
     * <p>Used by the Instructor "Slot Booked Students" view, which represents the booking
     * lifecycle rather than permanent assessment history. Bookings that have reached a
     * terminal state (EXPIRED, COMPLETED, CANCELLED) are deliberately excluded so a
     * cleaned-up or long-finished booking does not linger in the active view — the
     * student's completed history stays available through the results and report
     * endpoints, which read the permanent attempt/result trail instead.
     */
    List<StudentBooking> findByAssessment_AssessmentIdAndStatusInOrderByBookedAtDesc(
            Long assessmentId, Collection<StudentBooking.BookingStatus> statuses);

    /** All active bookings for a student across assessments. */
    List<StudentBooking> findByStudent_UserIdAndStatusIn(Integer userId, Collection<StudentBooking.BookingStatus> statuses);

    /** Count bookings for a student+assessment with a specific status. */
    long countByStudent_UserIdAndAssessment_AssessmentIdAndStatus(
            Integer userId, Long assessmentId, StudentBooking.BookingStatus status);

    /** Find active booking for a student+assessment (single active booking constraint). */
    @Query("SELECT sb FROM StudentBooking sb " +
           "WHERE sb.student.userId = :studentId " +
           "AND sb.assessment.assessmentId = :assessmentId " +
           "AND sb.status IN ('BOOKED', 'CONFIRMED', 'CHECKED_IN', 'IN_PROGRESS') " +
           "ORDER BY sb.bookedAt DESC")
    List<StudentBooking> findActiveBooking(
            @Param("studentId") Integer studentId,
            @Param("assessmentId") Long assessmentId);

    /**
     * Find active bookings for a student across ALL assessments of a level. Used to avoid
     * wrongly reverting a BOOKED level-progress status when the student's active booking is
     * on a sibling assessment of the same level (a level can hold multiple assessments).
     */
    @Query("SELECT sb FROM StudentBooking sb " +
           "WHERE sb.student.userId = :studentId " +
           "AND sb.assessment.level.levelId = :levelId " +
           "AND sb.status IN :statuses " +
           "ORDER BY sb.bookedAt DESC")
    List<StudentBooking> findActiveBookingsForLevel(
            @Param("studentId") Integer studentId,
            @Param("levelId") Long levelId,
            @Param("statuses") Collection<StudentBooking.BookingStatus> statuses);

    /**
     * Expire bookings whose booking slot has ended.
     *
     * <p>Covers every ACTIVE lifecycle status (BOOKED, CONFIRMED, CHECKED_IN,
     * IN_PROGRESS). CHECKED_IN and IN_PROGRESS were previously missing from this query
     * while {@code BookingEngine.ACTIVE_BOOKING_STATUSES} included them, so a student
     * who checked in and never completed kept an ACTIVE booking forever — holding a seat
     * and remaining in the Instructor booked-students view long after their slot ended.
     */
    @Query("SELECT sb FROM StudentBooking sb " +
           "JOIN sb.slot bs " +
           "WHERE sb.status IN ('BOOKED', 'CONFIRMED', 'CHECKED_IN', 'IN_PROGRESS') " +
           "AND bs.endDateTime < :now")
    List<StudentBooking> findExpiredBookings(@Param("now") java.time.LocalDateTime now);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM StudentBooking sb WHERE sb.assessment.id = :assessmentId")
    void deleteByAssessment_AssessmentId(@Param("assessmentId") Long assessmentId);

    void deleteByStudent_UserId(Integer userId);

    /** Bulk-delete ALL bookings referencing a booking slot (used by expired-slot cleanup). */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM StudentBooking sb WHERE sb.slot.slotId = :slotId")
    void deleteBySlot_SlotId(@Param("slotId") Long slotId);

    /** Count active bookings that reference any of the given allocation IDs. */
    @Query("SELECT COUNT(sb) FROM StudentBooking sb " +
           "WHERE sb.allocatedAllocationId IN :allocationIds " +
           "AND sb.status IN :statuses")
    long countByAllocatedAllocationIdsAndStatusIn(
            @Param("allocationIds") Collection<Long> allocationIds,
            @Param("statuses") Collection<StudentBooking.BookingStatus> statuses);

    /** Count all bookings with any of the given statuses. */
    long countByStatusIn(Collection<StudentBooking.BookingStatus> statuses);

    /** Find bookings for a specific slot. */
    List<StudentBooking> findBySlot_SlotIdAndStatusIn(Long slotId, Collection<StudentBooking.BookingStatus> statuses);

    /** Check if a slot overlaps with any of the student's active bookings. */
    @Query("SELECT COUNT(sb) > 0 FROM StudentBooking sb " +
           "JOIN sb.slot bs " +
           "WHERE sb.student.userId = :studentId " +
           "AND sb.status IN ('BOOKED', 'CONFIRMED', 'CHECKED_IN', 'IN_PROGRESS') " +
           "AND bs.startDateTime < :newEnd " +
           "AND bs.endDateTime > :newStart")
    boolean existsOverlappingBooking(
            @Param("studentId") Integer studentId,
            @Param("newStart") java.time.LocalDateTime newStart,
            @Param("newEnd") java.time.LocalDateTime newEnd);

    /** Find bookings that overlap a time window and are allocated to a specific venue name. */
    @Query("SELECT sb FROM StudentBooking sb " +
           "JOIN sb.slot bs " +
           "WHERE sb.status IN :statuses " +
           "AND sb.allocatedVenueName = :venueName " +
           "AND bs.startDateTime < :windowEnd " +
           "AND bs.endDateTime > :windowStart")
    List<StudentBooking> findOverlappingBookingsForVenue(
            @Param("windowStart") java.time.LocalDateTime windowStart,
            @Param("windowEnd") java.time.LocalDateTime windowEnd,
            @Param("venueName") String venueName,
            @Param("statuses") Collection<StudentBooking.BookingStatus> statuses);

    /**
     * Counts one student's active bookings overlapping the window on a specific allocation. */
    @Query("SELECT COUNT(sb) FROM StudentBooking sb " +
           "JOIN sb.slot bs " +
           "WHERE sb.student.userId = :studentId " +
           "AND sb.status IN :statuses " +
           "AND sb.allocatedAllocationId = :allocId " +
           "AND bs.startDateTime < :windowEnd " +
           "AND bs.endDateTime > :windowStart")
    long countAllocationOverlappingBookingsForStudent(
            @Param("allocId") Long allocId,
            @Param("studentId") Integer studentId,
            @Param("windowStart") java.time.LocalDateTime windowStart,
            @Param("windowEnd") java.time.LocalDateTime windowEnd,
            @Param("statuses") Collection<StudentBooking.BookingStatus> statuses);

    /**
     * Count total active bookings on ALL allocations of a venue during overlapping time windows.
     * Used for venue-level capacity enforcement to prevent overbooking the physical venue.
     * Does NOT use FOR UPDATE — called after the per-allocation FOR UPDATE already serializes.
     */
    @Query(value = "SELECT COUNT(b.booking_id) FROM student_bookings b "
            + "JOIN booking_slots bs ON b.slot_id = bs.slot_id "
            + "WHERE b.allocated_allocation_id IN :allocationIds "
            + "AND b.status IN ('BOOKED', 'CONFIRMED', 'CHECKED_IN', 'IN_PROGRESS') "
            + "AND bs.start_datetime < :windowEnd "
            + "AND bs.end_datetime > :windowStart",
            nativeQuery = true)
    long countVenueOverlappingBookings(
            @Param("allocationIds") Collection<Long> allocationIds,
            @Param("windowStart") java.time.LocalDateTime windowStart,
            @Param("windowEnd") java.time.LocalDateTime windowEnd);

    /**
     * Count total active bookings on ALL allocations of a venue during overlapping time windows,
     * excluding a specific student's own bookings (for re-book scenarios).
     */
    @Query(value = "SELECT COUNT(b.booking_id) FROM student_bookings b "
            + "JOIN booking_slots bs ON b.slot_id = bs.slot_id "
            + "WHERE b.allocated_allocation_id IN :allocationIds "
            + "AND b.status IN ('BOOKED', 'CONFIRMED', 'CHECKED_IN', 'IN_PROGRESS') "
            + "AND bs.start_datetime < :windowEnd "
            + "AND bs.end_datetime > :windowStart "
            + "AND b.student_id != :studentId",
            nativeQuery = true)
    long countVenueOverlappingBookingsExcludingStudent(
            @Param("allocationIds") Collection<Long> allocationIds,
            @Param("windowStart") java.time.LocalDateTime windowStart,
            @Param("windowEnd") java.time.LocalDateTime windowEnd,
            @Param("studentId") Integer studentId);

    /**
     * Locking-read (FOR UPDATE) per-allocation ("lane") capacity gate used at booking time.
     * Counts active bookings assigned to the given allocation whose slot is one of the given
     * (already window-overlapping) slot IDs. It reads the latest committed rows, ignoring the
     * REPEATABLE-READ snapshot, and locks ONLY student_bookings rows — never booking_slots.
     *
     * <p>The overlapping slot IDs are pre-computed by the caller via a plain (non-locking)
     * BookingSlot read. This matters for lock ordering: taking FOR UPDATE locks on a JOIN with
     * booking_slots (the previous form of this query) made some transactions hold a booking_slots
     * row lock while wanting the venue_allocation row lock, while others held the allocation lock
     * and wanted booking_slots rows — an AB-BA deadlock even though every booking transaction
     * acquires the slot lock first. Scoping the locking read to student_bookings only (and letting
     * the venue_allocation ROW lock, acquired before this query, serialize the whole count+insert
     * region per allocation) removes booking_slots from the lock graph entirely.
     */
    @Query(value = "SELECT COUNT(b.booking_id) FROM student_bookings b "
            + "WHERE b.allocated_allocation_id = :allocId "
            + "AND b.status IN ('BOOKED', 'CONFIRMED', 'CHECKED_IN', 'IN_PROGRESS') "
            + "AND b.slot_id IN :slotIds "
            + "FOR UPDATE",
            nativeQuery = true)
    long countAllocationOverlappingBookingsForUpdate(
            @Param("allocId") Long allocId,
            @Param("slotIds") Collection<Long> slotIds);
}
