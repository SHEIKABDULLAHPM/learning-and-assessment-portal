package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * The central lifecycle record for a single student's attempt on an assessment.
 *
 * <p>Before this entity existed, an attempt was inferred from
 * {@link AssessmentResult#getAttemptNumber()} and the booking consumed the slot;
 * an ALLOW_REATTEMPT override DELETED the previous result + submissions. This row
 * is the immutable per-attempt audit trail: it carries the attempt number, the
 * booking it references (slot), the lifecycle timestamps, the FROZEN per-attempt
 * question set, the device/session binding used for the single-device lock, and a
 * parent link so a reattempt always preserves the previous attempt.</p>
 *
 * <p>Lifecycle: {@code CREATED → ELIGIBLE → STARTED → IN_PROGRESS → SUBMITTED →
 * EVALUATING → COMPLETED} with terminal branches {@code ABANDONED / TERMINATED /
 * INVALIDATED / EXPIRED}. Old attempts are never deleted.</p>
 */
@Entity
@Table(name = "assessment_attempts")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long attemptId;

    @ManyToOne
    @JoinColumn(name = "assessment_id", nullable = false)
    @JsonIgnoreProperties({"questions"})
    private Assessment assessment;

    @ManyToOne
    @JoinColumn(name = "student_id", nullable = false)
    @JsonIgnoreProperties({"passwordHash", "accountStatus", "createdAt"})
    private User student;

    /** 1-based attempt number for this (assessment, student) — unique via uq_attempt. */
    @Column(name = "attempt_number", nullable = false)
    private Integer attemptNumber;

    /** 1-based reattempt cycle this attempt belongs to (V062). Set from
     *  {@code LevelProgressionService.registerAssessmentAttempt} at booking/attempt
     *  creation; cycle 1 unless the level's learning + quiz were reset by the
     *  per-cycle cap. NULL for level-less (legacy) attempts. */
    @Column(name = "attempt_cycle")
    private Integer attemptCycle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private AttemptStatus status = AttemptStatus.CREATED;

    /** The previous attempt this one supersedes (reattempt chain). Never nulled, never deleted. */
    @ManyToOne
    @JoinColumn(name = "parent_attempt_id")
    private AssessmentAttempt parentAttempt;

    /**
     * FROZEN ordered question set for this attempt (JSON array of questionIds).
     * Persisted the first time the student opens the exam, so refresh/reconnect and
     * the instructor report all see the exact same questions. NULL = not yet frozen.
     */
    @Column(name = "question_set_json", columnDefinition = "LONGTEXT")
    private String questionSetJson;

    /** Examination form identifier (e.g. FORM_A, FORM_B) assigned when the paper is drawn. */
    @Column(name = "form_code", length = 20)
    private String formCode;

    /** Deterministic seed for MCQ option randomization on this attempt. */
    @Column(name = "option_seed")
    private Long optionSeed;

    /** Device hash captured at start — enforces the single-device attempt lock. */
    @Column(name = "device_hash", length = 128)
    private String deviceHash;

    /** SHA-256 hash of the session token minted at exam start (single-device binding). */
    @Column(name = "session_token_hash", length = 128)
    private String sessionTokenHash;

    /** Finished result for this attempt (null until COMPLETED). */
    @ManyToOne
    @JoinColumn(name = "result_id")
    private AssessmentResult result;

    @Column(name = "booked_at")
    private LocalDateTime bookedAt;

    /**
     * The {@code student_bookings} row that produced this attempt.
     *
     * <p>Backed by the nullable {@code booking_id} column added in V045, which replaced the
     * legacy {@code slot_id} (dropped in V047). It records provenance — which seat this
     * attempt was created from — and is the direct route for any booking-scoped lookup,
     * instead of inferring the booking by {@code booked_at} proximity.</p>
     *
     * <p>It is a POINTER, not the source of truth: {@code student_bookings} rows are
     * transient by design (the V065 retention sweep deletes expired slots together with
     * their bookings, and assessment/course deletion cascades remove them). When a booking
     * goes, the retention sweep clears this pointer via
     * {@code AssessmentAttemptRepository.detachFromSlots}, so a NULL here is a normal
     * historical state, not corruption. The permanent record of the window is
     * {@link #slotStartAt} + {@link #deadlineAt}, which are snapshots on the attempt
     * itself; readers must never require this field to be non-null.</p>
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id")
    private StudentBooking booking;

    /**
     * Immutable snapshot of the booking slot's START for this attempt.
     *
     * <p>{@code student_bookings} rows are transient by design: the booking-slot
     * retention sweep (V065) deletes expired slots and their bookings, and
     * assessment/course deletion cascades remove them. This snapshot is what keeps
     * the historical timeline (assessment window) and the booked-students view
     * accurate long after the booking row is gone. It is paired with
     * {@link #deadlineAt}, which already stores the slot END.</p>
     *
     * <p>NULL only for attempts created before V066 (or for legacy bookings that
     * had no slot); readers then fall back to the live booking, then to
     * {@code deadlineAt - duration}.</p>
     */
    @Column(name = "slot_start_at")
    private LocalDateTime slotStartAt;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    /** Hard deadline for submission (slot end), used by the auto-submit/expiry paths. */
    @Column(name = "deadline_at")
    private LocalDateTime deadlineAt;

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "evaluated_at")
    private LocalDateTime evaluatedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    /** The effective deadline for this attempt (includes any granted extensions). */
    @Column(name = "effective_deadline_at")
    private LocalDateTime effectiveDeadlineAt;

    /** Total minutes of all extensions granted on this attempt. */
    @Column(name = "total_extension_minutes")
    @Builder.Default
    private Integer totalExtensionMinutes = 0;

    @OneToMany(mappedBy = "attempt", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<TimeExtension> timeExtensions = new ArrayList<>();

    public enum AttemptStatus {
        CREATED, ELIGIBLE, STARTED, IN_PROGRESS, SUBMITTED, EVALUATING, COMPLETED,
        ABANDONED, TERMINATED, INVALIDATED, EXPIRED
    }
}