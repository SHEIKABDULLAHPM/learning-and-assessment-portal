package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;
import com.miniprojects.learnandassessportal.security.EncryptedStringConverter;

import java.time.LocalDateTime;

@Entity
@Table(name = "proctoring_sessions", indexes = {
    @Index(name = "idx_session_student", columnList = "student_id"),
        @Index(name = "idx_session_assessment", columnList = "assessment_id"),
    @Index(name = "idx_session_status", columnList = "status")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProctoringSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String sessionId;

    @ManyToOne
    @JoinColumn(name = "assessment_id", nullable = false)
    private Assessment assessment;

    @ManyToOne
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    /**
     * The attempt this monitoring session governs (set at exam start after V035).
     * The attempt's device/session binding is mirrored here so the single-device
     * lock and the monitor stay attempt-scoped.
     */
    @ManyToOne
    @JoinColumn(name = "attempt_id")
    @JsonIgnoreProperties({"assessment", "student", "slot", "parentAttempt", "result", "questionSetJson"})
    private AssessmentAttempt attempt;

    @Column(columnDefinition = "LONGTEXT")
    @Convert(converter = EncryptedStringConverter.class)
    @JsonIgnore
    private String referenceEmbedding;

    @Builder.Default
    private Boolean webcamReady = false;

    @Builder.Default
    private Boolean screenReady = false;

    /**
     * Session lifecycle state.
     *
     * <p>{@link SessionStatus#APPROVED} no longer means "an instructor approved
     * this session" — the separate proctoring-approval step was removed. It now
     * means "setup finished, the student may launch the exam", which is exactly
     * the state a session is born in. Whether the student may actually launch is
     * decided by the ASSESSMENT ATTENDANCE roll call
     * ({@code AssessmentAttendanceService.assertPresentForLaunch}), which is the
     * single source of truth for eligibility.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private SessionStatus status = SessionStatus.APPROVED;

    /**
     * The instructor who rejected this candidate (misconduct during a live
     * exam), not an approval record.
     *
     * <p>The {@code approved_by} / {@code approved_at} / {@code approval_status}
     * columns still exist in the database so historical rows keep their values;
     * they are no longer mapped and are not written.
     */
    @ManyToOne
    @JoinColumn(name = "rejected_by")
    private User rejectedBy;

    private LocalDateTime rejectedAt;

    private String rejectionReason;

    @Builder.Default
    private Integer totalViolations = 0;

    @Builder.Default
    private Integer totalWarnings = 0;

    @Builder.Default
    private Integer tabSwitchCount = 0;

    @Builder.Default
    private Double riskScore = 0.0;

    // ------------------------------------------------------------------
    // Durable proctoring facts.
    //
    // These are maintained incrementally while violations exist so every report,
    // summary and threshold decision keeps working AFTER the retention sweep has
    // stripped evidence and deleted the underlying proctoring_violations rows.
    // Counters are never lowered by the sweep; they are only raised at violation time.
    // ------------------------------------------------------------------

    /** Durable count of LOW-severity events ever recorded for this session. */
    @Builder.Default
    @Column(name = "violation_low_count", nullable = false)
    private Integer violationLowCount = 0;

    @Builder.Default
    @Column(name = "violation_medium_count", nullable = false)
    private Integer violationMediumCount = 0;

    @Builder.Default
    @Column(name = "violation_high_count", nullable = false)
    private Integer violationHighCount = 0;

    @Builder.Default
    @Column(name = "violation_critical_count", nullable = false)
    private Integer violationCriticalCount = 0;

    /**
     * Durable count of FULLSCREEN_EXIT(_DETECTED) events. The report used to recount
     * these by walking the violation rows, which returns 0 once rows are deleted.
     */
    @Column(name = "fullscreen_exit_count")
    private Integer fullscreenExitCount;

    /**
     * Threshold bookkeeping: set once when this session reached the policy's maximum
     * violation count (the event that drove the termination / block decision).
     */
    @Builder.Default
    @Column(name = "threshold_reached", nullable = false)
    private Boolean thresholdReached = false;

    /** Reason that finally terminated this session (survives the violation rows). */
    @Column(name = "termination_reason_final", length = 64)
    private String terminationReasonFinal;

    private LocalDateTime terminatedAt;

    /**
     * Non-null once the retention sweep has deleted every violation row of this session.
     * Cosmetic/report marker only - it never blocks an attempt or an override.
     */
    @Column(name = "evidence_purged_at")
    private LocalDateTime evidencePurgedAt;

    /**
     * Manual legal/compliance hold. While set and in the future, the retention sweep
     * skips every violation row of this session (evidence AND events).
     */
    @Column(name = "hold_until")
    private LocalDateTime holdUntil;

    @Column(columnDefinition = "LONGTEXT")
    @JsonIgnore
    private String policySnapshotJson;

    private Integer policyVersion;

    @Builder.Default
    private Boolean flagged = false;

    @Column(columnDefinition = "TEXT")
    private String flagReason;

    @ManyToOne
    @JoinColumn(name = "flagged_by")
    private User flaggedBy;

    private LocalDateTime flaggedAt;

    @Builder.Default
    @Column(nullable = false)
    private LocalDateTime startedAt = LocalDateTime.now();

    private LocalDateTime endedAt;

    private LocalDateTime lastFrameAt;

    private LocalDateTime lastHeartbeatAt;

    private LocalDateTime reconnectedAt;

    @Column(length = 128)
    @JsonIgnore
    private String sessionTokenHash;

    private LocalDateTime sessionTokenIssuedAt;

    private LocalDateTime sessionTokenExpiresAt;

    @Column(length = 128)
    private String deviceHash;

    @Column(length = 255)
    private String userAgent;

    @Column(length = 120)
    private String devicePlatform;

    @Column(length = 80)
    private String screenResolution;

    @Column(length = 80)
    private String timezone;

    @Column(length = 80)
    private String ipAddress;

    public enum SessionStatus {
        APPROVED, IN_PROGRESS, INTERRUPTED, COMPLETED, EXPIRED, ABANDONED, TERMINATED, ENDED, REJECTED, INVALIDATED, RECONNECTED
    }
}
