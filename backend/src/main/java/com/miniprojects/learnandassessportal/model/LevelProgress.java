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

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
