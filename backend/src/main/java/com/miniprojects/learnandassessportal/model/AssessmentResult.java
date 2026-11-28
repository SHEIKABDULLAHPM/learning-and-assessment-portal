package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;

@Entity
@Table(name = "assessment_results")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long resultId;

    @ManyToOne
    @JoinColumn(name = "assessment_id", nullable = false)
    @JsonIgnoreProperties({"questions"})
    private Assessment assessment;

    @ManyToOne
    @JoinColumn(name = "student_id", nullable = false)
    @JsonIgnoreProperties({"passwordHash", "accountStatus", "createdAt"})
    private User student;

    /**
     * The finished attempt this result belongs to (set at finish time after V035).
     * The attempt itself also points back via {@link AssessmentAttempt#getResult()}.
     */
    @ManyToOne
    @JoinColumn(name = "attempt_id")
    @JsonIgnoreProperties({"assessment", "student", "slot", "parentAttempt", "result", "questionSetJson"})
    private AssessmentAttempt attempt;

    @Column(nullable = false)
    @Builder.Default
    private Double totalScore = 0.0;

    @Column(nullable = false)
    @Builder.Default
    private Double maxScore = 100.0;

    @Column(nullable = false)
    @Builder.Default
    private Double percentage = 0.0;

    @Column(nullable = false)
    @Builder.Default
    private Boolean codeReviewEligible = false;

    @Column(nullable = false)
    @Builder.Default
    private Integer attemptNumber = 1;

    @Column(columnDefinition = "TEXT")
    private String studentComment;

    @Column(columnDefinition = "TEXT")
    private String instructorFeedback;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    private ReviewStatus reviewStatus = ReviewStatus.PENDING;

    @Column(nullable = false)
    @Builder.Default
    private Boolean published = true;

    /**
     * Correction-workflow final status of the result. IMMEDIATE (automatic
     * correction) assessments set this at finish from the score; MANUAL (manual
     * correction) assessments stay PENDING until the instructor issues a
     * CLEARED / NOT_CLEARED / BLOCKED verdict. This is the student-visible
     * result status and is independent of {@code reviewStatus} (code review).
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "final_status", nullable = false)
    @Builder.Default
    private FinalStatus finalStatus = FinalStatus.PENDING;

    /**
     * Instructor-supplied reason attached to a manual-correction verdict. Emitted
     * to the student's result page and to the level-progression history when a
     * verdict transitions progression.
     */
    @Column(name = "verdict_reason", length = 1000)
    private String verdictReason;

    /**
     * Immutable grading snapshot taken at finish time: the overall totals, the derived
     * overall status, every category's marks/thresholds/status and the scoring
     * configuration fingerprint that produced them. Written once, never rewritten, and
     * read in preference to live configuration so that later edits to the assessment's
     * scoring settings cannot retroactively alter a finalized result.
     *
     * <p>Null for results graded before this feature existed — those keep their historical
     * live-derived rendering and are deliberately not backfilled.
     */
    @Column(name = "grading_snapshot_json", columnDefinition = "LONGTEXT")
    private String gradingSnapshotJson;

    /**
     * FORMAT version of {@link #gradingSnapshotJson} (currently {@code 1}), so a future
     * change to the snapshot shape can be detected and read defensively. This is not the
     * scoring-configuration version — that is the deterministic fingerprint stored inside
     * the JSON.
     */
    @Column(name = "snapshot_version")
    private Integer snapshotVersion;

    @Builder.Default
    private LocalDateTime completedAt = LocalDateTime.now();

    @Builder.Default
    private Integer bookmarkedCount = 0;

    public enum ReviewStatus {
        PENDING, REVIEW_REQUESTED, REVIEWED
    }

    /** Correction-workflow final verdict for a result (see {@link #finalStatus}). */
    public enum FinalStatus {
        PENDING, CLEARED, NOT_CLEARED, BLOCKED
    }
}
