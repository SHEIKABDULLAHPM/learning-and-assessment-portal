package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.BookingSlot;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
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
     * - Opens at <= now
     * - End time > now
     * - Has remaining capacity
     */
    @Query("SELECT DISTINCT bs FROM BookingSlot bs " +
           "JOIN bs.eligibilities be " +
           "WHERE be.assessment.assessmentId = :assessmentId " +
            "AND (be.course IS NULL OR be.course.courseId = :courseId) " +
            "AND (be.level IS NULL OR be.level.levelId = :levelId) " +
           "AND bs.status = 'ACTIVE' " +
           "AND bs.opensAt <= :now " +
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
           "JOIN bs.eligibilities be " +
           "WHERE be.course.courseId = :courseId " +
           "AND be.level.levelId = :levelId " +
           "AND bs.status = 'ACTIVE' " +
           "AND bs.opensAt <= :now " +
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
           "JOIN bs.eligibilities be " +
           "WHERE be.course.courseId = :courseId " +
           "AND bs.status = 'ACTIVE' " +
           "AND bs.opensAt <= :now " +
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

    /**
     * Find slots by status and end time (for expiration sweep).
     */
    List<BookingSlot> findByStatusAndEndDateTimeBefore(
            BookingSlot.SlotStatus status, LocalDateTime now);

    /**
     * Count slots by status.
     */
    long countByStatus(BookingSlot.SlotStatus status);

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
           "JOIN bs.eligibilities be " +
           "WHERE be.course.courseId = :courseId " +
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
           "JOIN bs.eligibilities be " +
           "WHERE be.assessment.assessmentId = :assessmentId " +
           "ORDER BY bs.startDateTime ASC")
    List<BookingSlot> findByAssessmentId(@Param("assessmentId") Long assessmentId);
}
