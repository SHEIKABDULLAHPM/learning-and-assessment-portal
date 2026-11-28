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

    /** Bookings created inside the window (dashboard "bookings today"). */
    long countByBookedAtBetween(java.time.LocalDateTime from, java.time.LocalDateTime to);

    /**
     * Admin booking view. Filters are optional, while the joins keep the response
     * mapping inside the transaction and avoid lazy-loading failures.
     */
    @Query("SELECT b FROM StudentBooking b " +
           "JOIN FETCH b.student " +
           "JOIN FETCH b.assessment a " +
           "JOIN FETCH b.course " +
           "LEFT JOIN FETCH b.level " +
           "LEFT JOIN FETCH b.slot s " +
           "WHERE (:assessmentId IS NULL OR a.assessmentId = :assessmentId) " +
           "AND (:slotId IS NULL OR s.slotId = :slotId) " +
           "AND (:studentId IS NULL OR b.student.userId = :studentId) " +
           "AND (:status IS NULL OR b.status = :status) " +
           "ORDER BY b.bookedAt DESC")
    List<StudentBooking> findForAdmin(
            @Param("assessmentId") Long assessmentId,
            @Param("slotId") Long slotId,
            @Param("studentId") Integer studentId,
            @Param("status") StudentBooking.BookingStatus status);

    /**
     * Loads a booking under an exclusive row lock.
     *
     * <p>Used to serialise default-attendance materialisation for one seat. The attendance
     * row's unique key is {@code booking_id}, so it is the booking row that every competing
     * caller must queue on: holding it exclusively guarantees that only one transaction at
     * a time can be inside the create-if-absent branch for a given seat. Same pattern as
     * {@code BookingSlotRepository.findByIdForUpdate}.</p>
     */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM StudentBooking b WHERE b.bookingId = :bookingId")
    Optional<StudentBooking> findByIdForUpdate(@Param("bookingId") Long bookingId);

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
           "LEFT JOIN FETCH sb.slot " +
           "WHERE sb.student.userId = :studentId " +
           "AND sb.assessment.assessmentId = :assessmentId " +
           "AND sb.status IN ('BOOKED', 'CONFIRMED', 'CHECKED_IN', 'IN_PROGRESS') " +
           "ORDER BY sb.bookedAt DESC")
    List<StudentBooking> findActiveBooking(
            @Param("studentId") Integer studentId,
            @Param("assessmentId") Long assessmentId);

    /**
     * Loads active booking under an exclusive row lock (PESSIMISTIC_WRITE).
     * Serializes concurrent session creation and exam starts across distributed backend instances.
     */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT sb FROM StudentBooking sb " +
           "LEFT JOIN FETCH sb.slot " +
           "WHERE sb.student.userId = :studentId " +
           "AND sb.assessment.assessmentId = :assessmentId " +
           "AND sb.status IN ('BOOKED', 'CONFIRMED', 'CHECKED_IN', 'IN_PROGRESS') " +
           "ORDER BY sb.bookedAt DESC")
    List<StudentBooking> findActiveBookingForUpdate(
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
     * Every ACTIVE booking on one assessment, oldest booking first — i.e. the order seats
     * were taken, which is the order an instructor works through a roll-call.
     *
     * <p>Used by the attendance roll-call so the sheet is built from the BOOKINGS rather
     * than from the attendance table: a student who has just booked but has not yet opened
     * the student waiting screen still appears on the roll-call (as ABSENT), instead of
     * being invisible until they happen to trigger their own row's creation.</p>
     */
    @Query("SELECT sb FROM StudentBooking sb " +
           "WHERE sb.assessment.assessmentId = :assessmentId " +
           "AND sb.status IN :statuses " +
           "ORDER BY sb.bookedAt ASC")
    List<StudentBooking> findActiveBookingsForAssessment(
            @Param("assessmentId") Long assessmentId,
            @Param("statuses") Collection<StudentBooking.BookingStatus> statuses);

    /**
     * Every ACTIVE booking across a set of assessments — the cross-course roll-call query.
     *
     * <p>The caller supplies the assessment ids it is allowed to see, so ownership filtering
     * happens BEFORE the query rather than after: another instructor's bookings are never
     * loaded into memory, and there is no post-filter step that could accidentally widen the
     * result set.</p>
     */
    @Query("SELECT sb FROM StudentBooking sb " +
           "WHERE sb.assessment.assessmentId IN :assessmentIds " +
           "AND sb.status IN :statuses")
    List<StudentBooking> findActiveBookingsForAssessments(
            @Param("assessmentIds") Collection<Long> assessmentIds,
            @Param("statuses") Collection<StudentBooking.BookingStatus> statuses);

    /**
     * Every booking row the instructor's Slot Booked Students roster is allowed to show
     * for a set of assessments: the still-active ones, PLUS any row whose slot ended
     * inside the notice window.
     *
     * <p>The second branch is what keeps an unattended seat visible. A student who booked
     * and never showed has their booking flipped to EXPIRED by the sweep, and a completed
     * attempt is COMPLETED — both are excluded by the active-status query, which is why
     * the booked-students view showed an empty roster for a genuinely booked seat.</p>
     *
     * <p>{@code noticeCutoff} is {@code istNow - noticeHours} (Asia/Kolkata), so the SQL
     * window is exactly the student-side notice window computed by
     * {@code BookingNoticeService}; the caller re-applies the same rule in Java through
     * {@code AssessmentService.isBookingWithinNoticeWindow}. Passing a cutoff far in the
     * past is safe — the row set only ever shrinks.</p>
     *
     * <p>Ownership filtering still happens BEFORE this query (the caller passes only
     * assessments it may see), so another instructor's bookings are never loaded.</p>
     */
    @Query("SELECT sb FROM StudentBooking sb " +
           "LEFT JOIN sb.slot bs " +
           "WHERE sb.assessment.assessmentId IN :assessmentIds " +
           "AND (sb.status IN :activeStatuses " +
           "     OR (bs IS NOT NULL AND bs.endDateTime IS NOT NULL AND bs.endDateTime > :noticeCutoff))")
    List<StudentBooking> findBookingsVisibleForAssessments(
            @Param("assessmentIds") Collection<Long> assessmentIds,
            @Param("activeStatuses") Collection<StudentBooking.BookingStatus> activeStatuses,
            @Param("noticeCutoff") java.time.LocalDateTime noticeCutoff);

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

    /**
     * Scalar facts about every booking on a slot: status, student id, level id.
     *
     * <p>ID/scalar projection only — the admin delete path needs the 409 decision and the
     * affected (student, level) pairs, then bulk-deletes the subtree. Hydrating
     * {@link com.miniprojects.learnandassessportal.model.StudentBooking} here would leave
     * managed instances pointing at a slot that the bulk delete orphans, and the next
     * auto-flush would fail with {@code TransientObjectException}.
     *
     * <p>A {@code null} level id is a level-less booking: there is no progress row to
     * reconcile for it.
     */
    @Query("SELECT sb.status, sb.student.userId, sb.level.levelId "
            + "FROM StudentBooking sb WHERE sb.slot.slotId = :slotId")
    List<Object[]> findSlotBookingFacts(@Param("slotId") Long slotId);

    /** Count active bookings that reference any of the given allocation IDs. */
    @Query("SELECT COUNT(sb) FROM StudentBooking sb " +
           "WHERE sb.allocatedAllocationId IN :allocationIds " +
           "AND sb.status IN :statuses")
    long countByAllocatedAllocationIdsAndStatusIn(
            @Param("allocationIds") Collection<Long> allocationIds,
            @Param("statuses") Collection<StudentBooking.BookingStatus> statuses);

    /** Count all bookings with any of the given statuses. */
    long countByStatusIn(Collection<StudentBooking.BookingStatus> statuses);

    /** NO ACTION FK guard: a level that still has student bookings cannot be deleted. */
    long countByLevel_LevelId(Long levelId);

    /** Find bookings for a specific slot. */
    List<StudentBooking> findBySlot_SlotIdAndStatusIn(Long slotId, Collection<StudentBooking.BookingStatus> statuses);

    /** Find EVERY booking a slot holds, whatever its status — used by the admin
     *  slot delete so the 409 is decided by real rows (not a possibly-stale
     *  counter) and so each affected student can be reconciled afterwards. */
    List<StudentBooking> findBySlot_SlotId(Long slotId);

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

    /**
     * Same overlap test, ignoring one booking — the one being rescheduled.
     *
     * <p>Without the exclusion a move is judged against the seat it is leaving, so sliding a
     * student from 09:00–10:00 onto 09:30–10:30 would be refused as "overlapping" even
     * though after the move they hold exactly one seat. The seat being moved is the only
     * booking allowed to overlap its own target.</p>
     */
    @Query("SELECT COUNT(sb) > 0 FROM StudentBooking sb " +
           "JOIN sb.slot bs " +
           "WHERE sb.student.userId = :studentId " +
           "AND sb.bookingId <> :excludeBookingId " +
           "AND sb.status IN ('BOOKED', 'CONFIRMED', 'CHECKED_IN', 'IN_PROGRESS') " +
           "AND bs.startDateTime < :newEnd " +
           "AND bs.endDateTime > :newStart")
    boolean existsOverlappingBookingExcluding(
            @Param("studentId") Integer studentId,
            @Param("newStart") java.time.LocalDateTime newStart,
            @Param("newEnd") java.time.LocalDateTime newEnd,
            @Param("excludeBookingId") Long excludeBookingId);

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
