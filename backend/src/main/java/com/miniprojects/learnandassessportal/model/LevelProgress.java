package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "level_progress", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"level_id", "student_id"}, name = "uq_level_progress")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class LevelProgress {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "level_id", nullable = false)
    @JsonIgnoreProperties({"course"})
    private CourseLevel level;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    @JsonIgnoreProperties({"passwordHash", "accountStatus", "createdAt"})
    private User student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id", nullable = false)
    @JsonIgnoreProperties({"instructor"})
    private Course course;

    @Enumerated(EnumType.STRING)
    @Column(name = "learning_status", nullable = false)
    @Builder.Default
    private LearningStatus learningStatus = LearningStatus.NOT_STARTED;

    @Enumerated(EnumType.STRING)
    @Column(name = "quiz_status", nullable = false)
    @Builder.Default
    private QuizStatus quizStatus = QuizStatus.LOCKED;

    @Enumerated(EnumType.STRING)
    @Column(name = "assessment_status", nullable = false)
    @Builder.Default
    private AssessmentStatus assessmentStatus = AssessmentStatus.LOCKED;

    @Enumerated(EnumType.STRING)
    @Column(name = "level_status", nullable = false)
    @Builder.Default
    private LevelOverallStatus levelStatus = LevelOverallStatus.LOCKED;

    @Enumerated(EnumType.STRING)
    @Column(name = "overall_status", nullable = false)
    @Builder.Default
    private OverallStatus overallStatus = OverallStatus.NOT_STARTED;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    /**
     * Current reattempt cycle for this (student, level) pair (V062). Starts at 1;
     * incremented by {@code LevelProgressionService.resetLevelForRedo} when the
     * per-cycle attempt cap is reached and the level's learning + quiz reset for a
     * fresh cycle. {@code assessment_attempts.attempt_cycle} is tagged with this
     * value at booking/attempt-creation time.
     */
    @Column(name = "current_attempt_cycle", nullable = false)
    @Builder.Default
    private Integer currentAttemptCycle = 1;

    /** Assessment attempts used in the CURRENT cycle (V062). Incremented at booking
     *  time by {@code LevelProgressionService.registerAssessmentAttempt}; reset to 0
     *  by the cycle reset. Compared against {@code CourseLevel.attemptLimit} (the
     *  per-cycle cap) at booking and at assessment fail time. */
    @Column(name = "current_cycle_attempt_count", nullable = false)
    @Builder.Default
    private Integer currentCycleAttemptCount = 0;

    /** Assessment attempts used ACROSS ALL cycles (V062) — monotonic, never reset. */
    @Column(name = "total_attempt_count", nullable = false)
    @Builder.Default
    private Integer totalAttemptCount = 0;

    /**
     * Canonical student progression status. This is the SINGLE authoritative
     * per-level progression decision (CLEARED / NOT_CLEARED / BLOCKED), separate
     * from the operational phase enums above (learning/quiz/assessment) which
     * describe the day-to-day workflow state. LOCKED is NEVER persisted here —
     * it is only a derived access state computed from the preceding level.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "progress_status", nullable = false)
    @Builder.Default
    private ProgressStatus progressStatus = ProgressStatus.NOT_CLEARED;

    public enum LearningStatus {
        NOT_STARTED, IN_PROGRESS, COMPLETED
    }

    public enum QuizStatus {
        LOCKED, AVAILABLE, IN_PROGRESS, PASSED, FAILED, ATTEMPTS_EXHAUSTED
    }

    public enum AssessmentStatus {
        LOCKED, ELIGIBLE, BOOKING_REQUIRED, BOOKED, IN_PROGRESS, SUBMITTED, EVALUATING, PASSED, FAILED, TERMINATED, EXPIRED
    }

    public enum LevelOverallStatus {
        LOCKED, AVAILABLE, IN_PROGRESS, COMPLETED, FAILED, REATTEMPT_REQUIRED
    }

    public enum OverallStatus {
        NOT_STARTED, IN_PROGRESS, COMPLETED
    }

    /**
     * Canonical progression status for a (student, level) pair.
     * <ul>
     *   <li>CLEARED — the level's assessment was passed; the next level is unlocked.</li>
     *   <li>NOT_CLEARED — the assessment was not completed/cleared; subsequent levels stay locked.</li>
     *   <li>BLOCKED — a confirmed blocking decision (business/proctoring, admin override); progression restricted.</li>
     * </ul>
     * LOCKED is intentionally absent: it is a derived access state, never persisted.
     */
    public enum ProgressStatus {
        CLEARED, NOT_CLEARED, BLOCKED
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
