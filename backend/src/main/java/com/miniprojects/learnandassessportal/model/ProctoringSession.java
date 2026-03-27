<<<<<<< Updated upstream
package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "proctoring_sessions")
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

    @Column(columnDefinition = "TEXT")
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
    private Double riskScore = 0.0;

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
    private String sessionTokenHash;

    public enum ApprovalStatus {
        PENDING, APPROVED, REJECTED
    }

    public enum SessionStatus {
        PENDING_APPROVAL, APPROVED, IN_PROGRESS, COMPLETED, TERMINATED, ENDED, REJECTED, INVALIDATED, RECONNECTED
    }
}
=======
package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "proctoring_sessions")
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

    @Column(columnDefinition = "TEXT")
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
    private Double riskScore = 0.0;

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
    private String sessionTokenHash;

    public enum ApprovalStatus {
        PENDING, APPROVED, REJECTED
    }

    public enum SessionStatus {
        PENDING_APPROVAL, APPROVED, IN_PROGRESS, COMPLETED, TERMINATED, ENDED, REJECTED, INVALIDATED, RECONNECTED
    }
}
>>>>>>> Stashed changes
