package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.BookingSlot;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface BookingSlotRepository extends JpaRepository<BookingSlot, Long> {

    /**
     * Find all active, bookable slots for a specific assessment.
     * Joins through BookingSlotEligibility to find slots eligible for the assessment.
     * Only returns slots that are:
     * - ACTIVE
     * - Opens at <= now (Booking Availability)
     * - Booking window not yet closed (closesAt null = open until the slot ends)
     * - End time > now
     * - Has remaining capacity
     *
     * <p><b>Eligibility rows are scope selectors, not assessment lists.</b> A
     * {@code booking_slot_eligibilities} row copied from an admin
     * {@code allocation_eligibilities} row is a hierarchical wildcard: a NULL course
     * means "all courses", NULL level "all levels in the course" and NULL assessment
     * "all assessments in the level" (see
     * {@link AllocationEligibilityRepository#existsDuplicate} and
     * {@code AllocationEligibilityService}, which both support all three being null).
     * A venue allocation configured course-wide therefore has to be bookable by every
     * assessment of that course. Matching {@code be.assessment} by exact id only made
     * those admin-configured slots invisible to every assessment, which surfaced to
     * students as "No booking slots available".
     *
     * <p>The wildcards never widen visibility across courses: the course predicate still
     * binds the row to the assessment's own course.
     */
    @Query("SELECT DISTINCT bs FROM BookingSlot bs " +
           "LEFT JOIN bs.eligibilities be " +
           "LEFT JOIN be.assessment a " +
           "LEFT JOIN be.course c " +
           "LEFT JOIN be.level l " +
           "WHERE (be.eligibilityId IS NULL OR (" +
           "  (a.assessmentId IS NULL OR a.assessmentId = :assessmentId) " +
           "  AND (c.courseId IS NULL OR c.courseId = :courseId) " +
           "  AND (l.levelId IS NULL OR l.levelId = :levelId)" +
           ")) " +
           "AND bs.status = 'ACTIVE' " +
           "AND (bs.opensAt IS NULL OR bs.opensAt <= :now) " +
           "AND (bs.closesAt IS NULL OR bs.closesAt > :now) " +
           "AND bs.startDateTime > :now " +
           "AND bs.endDateTime > :now " +
           "AND bs.bookedCount < bs.maxCapacity " +
           "ORDER BY bs.startDateTime ASC")
    List<BookingSlot> findBookableSlotsForAssessment(
            @Param("assessmentId") Long assessmentId,
            @Param("courseId") Integer courseId,
            @Param("levelId") Long levelId,
            @Param("now") LocalDateTime now);

    /**
     * Find all active, bookable slots for a course and level.
     * Joins through BookingSlotEligibility to find eligible slots.
     */
    @Query("SELECT DISTINCT bs FROM BookingSlot bs " +
           "LEFT JOIN bs.eligibilities be " +
           "LEFT JOIN be.course c " +
           "LEFT JOIN be.level l " +
           "WHERE (be.eligibilityId IS NULL OR (" +
           "  (c.courseId IS NULL OR c.courseId = :courseId) " +
           "  AND (l.levelId IS NULL OR l.levelId = :levelId)" +
           ")) " +
           "AND bs.status = 'ACTIVE' " +
           "AND (bs.opensAt IS NULL OR bs.opensAt <= :now) " +
           "AND (bs.closesAt IS NULL OR bs.closesAt > :now) " +
           "AND bs.startDateTime > :now " +
           "AND bs.endDateTime > :now " +
           "AND bs.bookedCount < bs.maxCapacity " +
           "ORDER BY bs.startDateTime ASC")
    List<BookingSlot> findBookableSlotsForCourseLevel(
            @Param("courseId") Integer courseId,
            @Param("levelId") Long levelId,
            @Param("now") LocalDateTime now);

    /**
     * Find all active, bookable slots for a course (all levels/assessments).
     */
    @Query("SELECT DISTINCT bs FROM BookingSlot bs " +
           "LEFT JOIN bs.eligibilities be " +
           "LEFT JOIN be.course c " +
           "WHERE (be.eligibilityId IS NULL OR c.courseId IS NULL OR c.courseId = :courseId) " +
           "AND bs.status = 'ACTIVE' " +
           "AND (bs.opensAt IS NULL OR bs.opensAt <= :now) " +
           "AND (bs.closesAt IS NULL OR bs.closesAt > :now) " +
           "AND bs.startDateTime > :now " +
           "AND bs.endDateTime > :now " +
           "AND bs.bookedCount < bs.maxCapacity " +
           "ORDER BY bs.startDateTime ASC")
    List<BookingSlot> findBookableSlotsForCourse(
            @Param("courseId") Integer courseId,
            @Param("now") LocalDateTime now);

    /**
     * Find all active slots (for admin listing).
     */
    List<BookingSlot> findByStatusOrderByStartDateTimeAsc(BookingSlot.SlotStatus status);

    /** Slots with a given status — lets the admin list filter in the database. */
    List<BookingSlot> findByStatus(BookingSlot.SlotStatus status);

    /**
     * Find slots by status and end time (for expiration sweep).
     */
    List<BookingSlot> findByStatusAndEndDateTimeBefore(
            BookingSlot.SlotStatus status, LocalDateTime now);

    /**
     * Find only the IDs of slots matching a status whose end time is below a cutoff.
     *
     * <p>ID-only projection — deliberately does NOT return entities. The expired-slot
     * cleanup sweep deletes child rows (bookings/allocations/eligibilities) with bulk
     * JPQL, and materializing the {@code BookingSlot} entities into the same persistence
     * context caused {@code TransientObjectException} on the next auto-flush (persistent
     * entities referencing a bulk-orphaned {@code BookingSlot}). Working purely on IDs
     * keeps the context empty for the sweep's delete-only work.
     */
    @Query("SELECT bs.slotId FROM BookingSlot bs "
            + "WHERE bs.status = :status AND bs.endDateTime < :cutoff")
    List<Long> findIdsByStatusAndEndDateTimeBefore(
            @Param("status") BookingSlot.SlotStatus status,
            @Param("cutoff") LocalDateTime cutoff);

    /**
     * Scalar facts about one slot — status and end time only, no entity.
     *
     * <p>The admin delete path reads the window/status it needs and then bulk-deletes the
     * whole subtree, so it must never hold a managed {@link BookingSlot}: a materialized
     * slot orphaned by a {@code @Modifying} delete is what turns the final flush into
     * {@code TransientObjectException}. Empty list = the slot does not exist.
     */
    @Query("SELECT bs.status, bs.endDateTime FROM BookingSlot bs WHERE bs.slotId = :slotId")
    List<Object[]> findSlotFacts(@Param("slotId") Long slotId);

    /**
     * Bulk-delete a booking slot row by ID (used as the final step of expired-slot cleanup,
     * after its student_bookings/allocations/eligibilities have been bulk-deleted).
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM BookingSlot bs WHERE bs.slotId = :slotId")
    void deleteSlotByIdBulk(@Param("slotId") Long slotId);

    /**
     * Count slots by status.
     */
    long countByStatus(BookingSlot.SlotStatus status);

    /**
     * Count slots with a status whose window has not ended yet.
     *
     * <p>The admin dashboard's "active slots" figure must mean "still usable",
     * not "still ACTIVE in the column": the expiry sweep runs on a timer, so a
     * slot whose end time has passed can carry status ACTIVE for a short while.
     * Counting by status alone over-reported active capacity.
     */
    long countByStatusAndEndDateTimeAfter(BookingSlot.SlotStatus status, LocalDateTime now);

    /**
     * Pessimistic write lock for atomic capacity reservation.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT bs FROM BookingSlot bs WHERE bs.slotId = :id")
    Optional<BookingSlot> findByIdForUpdate(@Param("id") Long id);

    /**
     * Find slot by exact time window (start + end + duration) for deduplication.
     */
    Optional<BookingSlot> findByStartDateTimeAndEndDateTimeAndDurationMinutes(
            LocalDateTime startDateTime, LocalDateTime endDateTime, Integer durationMinutes);

    /**
     * Find all slots for admin filtering by course.
     */
    @Query("SELECT DISTINCT bs FROM BookingSlot bs " +
           "LEFT JOIN bs.eligibilities be " +
           "LEFT JOIN be.course c " +
           "WHERE (be.eligibilityId IS NULL OR c.courseId IS NULL OR c.courseId = :courseId) " +
           "ORDER BY bs.startDateTime ASC")
    List<BookingSlot> findByCourseId(@Param("courseId") Integer courseId);

    /**
     * Find all slot IDs that overlap a time window. PLAIN (non-locking) read — used only to
     * narrow the per-allocation lane-count to the relevant slots before the FOR UPDATE count on
     * student_bookings (which must not itself lock booking_slots rows, see
     * StudentBookingRepository#countAllocationOverlappingBookingsForUpdate).
     */
    @Query("SELECT bs.slotId FROM BookingSlot bs "
           + "WHERE bs.startDateTime < :windowEnd "
           + "AND bs.endDateTime > :windowStart")
    List<Long> findSlotIdsOverlappingWindow(
            @Param("windowStart") LocalDateTime windowStart,
            @Param("windowEnd") LocalDateTime windowEnd);

    /**
     * Find all slots for admin filtering by assessment.
     */
    @Query("SELECT DISTINCT bs FROM BookingSlot bs " +
           "LEFT JOIN bs.eligibilities be " +
           "LEFT JOIN be.assessment a " +
           "WHERE (be.eligibilityId IS NULL OR a.assessmentId IS NULL OR a.assessmentId = :assessmentId) " +
           "ORDER BY bs.startDateTime ASC")
    List<BookingSlot> findByAssessmentId(@Param("assessmentId") Long assessmentId);
}
