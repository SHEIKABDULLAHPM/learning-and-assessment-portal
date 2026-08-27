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

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private ApprovalStatus approvalStatus = ApprovalStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private SessionStatus status = SessionStatus.PENDING_APPROVAL;

    @ManyToOne
    @JoinColumn(name = "approved_by")
    private User approvedBy;

    private LocalDateTime approvedAt;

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

    public enum ApprovalStatus {
        PENDING, APPROVED, REJECTED
    }

    public enum SessionStatus {
        PENDING_APPROVAL, APPROVED, IN_PROGRESS, COMPLETED, TERMINATED, ENDED, REJECTED, INVALIDATED, RECONNECTED
    }
}
