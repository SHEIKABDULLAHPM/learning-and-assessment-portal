package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.StudentBooking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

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

    /** Count active bookings for a specific booking slot. */
    long countBySlot_SlotIdAndStatusIn(Long slotId, Collection<StudentBooking.BookingStatus> statuses);

    /** All bookings for an assessment (any status). */
    List<StudentBooking> findByAssessment_AssessmentIdOrderByBookedAtDesc(Long assessmentId);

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

    /** Expire bookings whose booking slot has ended. */
    @Query("SELECT sb FROM StudentBooking sb " +
           "JOIN sb.slot bs " +
           "WHERE sb.status IN ('BOOKED', 'CONFIRMED') " +
           "AND bs.endDateTime < :now")
    List<StudentBooking> findExpiredBookings(@Param("now") java.time.LocalDateTime now);

    void deleteByAssessment_AssessmentId(Long assessmentId);

    void deleteByStudent_UserId(Integer userId);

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
     * Count active bookings overlapping a time window that are assigned to a specific
     * venue allocation (a "lane"). Matches active bookings (via allocatedAllocationId). This is the exact
     * per-allocation capacity gate used at booking time.
     */
    @Query("SELECT COUNT(sb) FROM StudentBooking sb " +
           "JOIN sb.slot bs " +
           "WHERE sb.status IN :statuses " +
           "AND sb.allocatedAllocationId = :allocId " +
           "AND bs.startDateTime < :windowEnd " +
           "AND bs.endDateTime > :windowStart")
    long countAllocationOverlappingBookings(
            @Param("allocId") Long allocId,
            @Param("windowStart") java.time.LocalDateTime windowStart,
            @Param("windowEnd") java.time.LocalDateTime windowEnd,
            @Param("statuses") Collection<StudentBooking.BookingStatus> statuses);

    /** Counts one student's active bookings overlapping the window on a specific allocation. */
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
}
