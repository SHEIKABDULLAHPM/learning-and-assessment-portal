package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentAttendance;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AssessmentAttendanceRepository extends JpaRepository<AssessmentAttendance, Long> {

    Optional<AssessmentAttendance> findByBooking_BookingId(Long bookingId);

    /**
     * The bookings that carry a given mark, for a whole page of seats at once.
     *
     * <p>Only the booking id is selected: the booked-students roster asks one question —
     * "does this seat have an explicit PRESENT?" — and loading the attendance entities
     * (each of which joins an assessment, a slot and two users) to answer it would be a
     * heavier read than the per-row lookup this replaces.</p>
     */
    @Query("SELECT a.booking.bookingId FROM AssessmentAttendance a "
            + "WHERE a.booking.bookingId IN :bookingIds AND a.status = :status")
    List<Long> findBookingIdsByStatus(@Param("bookingIds") java.util.Collection<Long> bookingIds,
                                      @Param("status") AssessmentAttendance.Status status);

    /**
     * Attendance rows hold NO ACTION foreign keys on BOTH sides: {@code student_id} is the
     * subject and {@code marked_by} is the instructor. Deleting a user therefore failed for
     * any student who had ever been rolled call (every student who sat an exam) and for any
     * instructor who had marked somebody. These two operations make account deletion work
     * without destroying another user's attendance history.
     */
    void deleteByStudent_UserId(Integer userId);

    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true, flushAutomatically = true)
    @org.springframework.data.jpa.repository.Query(
            "update AssessmentAttendance a set a.markedBy = null where a.markedBy.userId = :userId")
    int clearMarkerByUserId(@Param("userId") Integer userId);

    /**
     * Every roll-call row of an assessment.
     *
     * <p>The row references the assessment (and its slot) with a NO ACTION key, so an
     * assessment that was ever rolled call could not be deleted: the parent delete was
     * refused with FK 1451 for exactly the assessments that had actually run an exam.
     * The cascade calls this before its parent rows are removed.</p>
     */
    void deleteByAssessment_AssessmentId(Long assessmentId);

    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true)
    @org.springframework.data.jpa.repository.Query("DELETE FROM AssessmentAttendance a WHERE a.slot.slotId = :slotId")
    void deleteBySlot_SlotId(@Param("slotId") Long slotId);

    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true)
    @org.springframework.data.jpa.repository.Query("DELETE FROM AssessmentAttendance a WHERE a.booking.bookingId = :bookingId")
    void deleteByBooking_BookingId(@Param("bookingId") Long bookingId);

    /**
     * Re-reads the row for a booking under a CURRENT read (a locking read), so the caller
     * observes the newest committed state even inside a REPEATATE READ transaction.
     *
     * <p>This is the second half of the safe default-materialisation pair. MySQL's default
     * REPEATATE READ serves an ordinary {@code SELECT} from a snapshot taken at the
     * transaction's first read, so a caller that arrived late to an insert race would still
     * report "no row" for a row another transaction has already committed, and would then
     * attempt a duplicate insert. A locking read bypasses the snapshot and sees it.</p>
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("SELECT a FROM AssessmentAttendance a WHERE a.booking.bookingId = :bookingId")
    Optional<AssessmentAttendance> findByBookingIdForUpdate(@Param("bookingId") Long bookingId);

    /**
     * Every attendance row for an assessment, oldest booking first.
     *
     * <p>Ordered by booking id because that is the order seats were taken, which is the
     * order an instructor works through a roll-call list.</p>
     *
     * <p>The join is explicitly LEFT: since V074 a booking pointer can be NULL (the
     * retention sweep deletes the booking and the FK clears only the pointer), and an
     * implicit/inner join would silently drop that history row from every read — keeping
     * the row in the database but making it unreachable. Orphans sort first under MySQL's
     * ASC default; callers decide for themselves whether to render them.</p>
     */
    @Query("SELECT a FROM AssessmentAttendance a LEFT JOIN a.booking b "
            + "WHERE a.assessment.assessmentId = :assessmentId ORDER BY b.bookingId ASC")
    List<AssessmentAttendance> findByAssessmentId(@Param("assessmentId") Long assessmentId);

    @Query("SELECT a FROM AssessmentAttendance a LEFT JOIN a.booking b "
            + "WHERE a.assessment.assessmentId = :assessmentId AND a.status = :status ORDER BY b.bookingId ASC")
    List<AssessmentAttendance> findByAssessmentIdAndStatus(@Param("assessmentId") Long assessmentId,
                                                           @Param("status") AssessmentAttendance.Status status);

    long countByAssessment_AssessmentIdAndStatus(Long assessmentId, AssessmentAttendance.Status status);
}