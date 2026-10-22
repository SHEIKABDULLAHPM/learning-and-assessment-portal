package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Instructor-marked attendance for one student's seat in one booked assessment slot.
 *
 * <p>This is the authoritative record behind the pre-exam attendance step. It replaces
 * what used to be a purely client-side self-declaration, where the student's own browser
 * held a {@code useState('PRESENT')} flag and chose their own attendance — nothing the
 * server ever saw, and therefore nothing the server could enforce.</p>
 *
 * <p>Contract:</p>
 * <ul>
 *   <li>One row per {@link StudentBooking}. Keying on the booking rather than on
 *       (student, assessment) is deliberate: a student who is marked absent and
 *       re-books holds a NEW booking, and that new seat must start ABSENT. Carrying a
 *       stale PRESENT across bookings would let a student skip roll-call by re-booking.</li>
 *   <li>{@link Status#ABSENT} is the default in both this model and the database
 *       column, so a missing or half-written row can never grant exam access. The
 *       system fails closed.</li>
 *   <li>Only the owning instructor (or an admin) may change {@code status}; the student
 *       can read their own row but never write it.</li>
 *   <li>{@code markedBy} / {@code markedAt} make the roll-call auditable.</li>
 * </ul>
 */
@Entity
@Table(name = "assessment_attendance", uniqueConstraints = {
    @UniqueConstraint(name = "uq_attendance_booking", columnNames = {"booking_id"})
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentAttendance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long attendanceId;

    /**
     * The seat this row records, or {@code null} once the booking itself was purged.
     *
     * <p>Nullable by design (V074): {@code student_bookings} is transient — the retention
     * sweep, admin slot delete and course/assessment cascades all remove it — and this
     * row is the permanent audit record of who was marked PRESENT or ABSENT. The FK is
     * {@code ON DELETE SET NULL}, so deleting the booking clears only this pointer; the
     * status, marker and timestamp stay. Readers must treat {@code null} as "history of a
     * purged seat": the roll-call is built from live bookings and skips it, while history
     * views keep returning it.</p>
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id")
    @JsonIgnoreProperties({"slot", "assessment", "course", "level", "student"})
    private StudentBooking booking;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assessment_id", nullable = false)
    @JsonIgnoreProperties({"sections", "questions", "proctoringPolicy", "instructor", "course", "level"})
    private Assessment assessment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "slot_id")
    @JsonIgnoreProperties({"allocations", "eligibilities"})
    private BookingSlot slot;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    @JsonIgnoreProperties({"passwordHash", "accountStatus", "createdAt"})
    private User student;

    /**
     * Defaults to {@link Status#ABSENT}. Never null — an unmarked student is absent.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private Status status = Status.ABSENT;

    /** The instructor/admin who decided this, or null while still unmarked. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "marked_by")
    @JsonIgnoreProperties({"passwordHash", "accountStatus", "createdAt"})
    private User markedBy;

    @Column(name = "marked_at")
    private LocalDateTime markedAt;

    /**
     * When this entry was formally RETIRED from the roll call, or null while it is
     * still active.
     *
     * <p>Stamped by the expiry sweep once the seat has ended AND its configured
     * cleanup period ({@code booking_slot_cleanup_hours}) has passed — the same
     * deadline the retention sweep uses to delete the slot.</p>
     *
     * <p>The ROW is kept forever — it is the historical record of who was booked,
     * who was marked and when. Only the ENTRY leaves the instructor's active list:
     * a seat whose slot has ended is dropped from that list immediately, and this
     * stamp makes the retirement explicit and durable, so an expired entry can
     * never come back onto the list.</p>
     */
    @Column(name = "expired_at")
    private LocalDateTime expiredAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public enum Status {
        ABSENT,
        PRESENT
    }

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
        if (status == null) status = Status.ABSENT;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    /** True only for an explicit PRESENT mark — the single value that grants exam access. */
    public boolean isPresent() {
        return status == Status.PRESENT;
    }

    /** True once this entry has been retired from the active roll-call. */
    public boolean isExpired() {
        return expiredAt != null;
    }
}