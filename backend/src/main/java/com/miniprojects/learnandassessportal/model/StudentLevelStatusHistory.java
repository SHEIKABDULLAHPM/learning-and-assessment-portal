package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Immutable audit trail of every student level-status change.
 * Rows are never updated or deleted in normal operation — each progression
 * transition writes one history row with the previous/new status, the change
 * source, and (when applicable) the admin/instructor who authorized it.
 */
@Entity
@Table(name = "student_level_status_history", indexes = {
    @Index(name = "idx_slsh_student", columnList = "student_id"),
    @Index(name = "idx_slsh_course", columnList = "course_id"),
    @Index(name = "idx_slsh_level", columnList = "level_id"),
    @Index(name = "idx_slsh_status", columnList = "new_status"),
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class StudentLevelStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long historyId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    @JsonIgnoreProperties({"passwordHash", "accountStatus", "createdAt"})
    private User student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id", nullable = false)
    @JsonIgnoreProperties({"instructor"})
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "level_id", nullable = false)
    private CourseLevel level;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status")
    private LevelProgress.ProgressStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false)
    private LevelProgress.ProgressStatus newStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "change_source", nullable = false)
    private ChangeSource changeSource;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "changed_by")
    @JsonIgnoreProperties({"passwordHash", "accountStatus", "createdAt"})
    private User changedBy;

    @Column(columnDefinition = "TEXT")
    private String reason;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    /** Origin of the progression decision. */
    public enum ChangeSource {
        /** Assessment result (pass → CLEARED, fail/terminated → NOT_CLEARED). */
        ASSESSMENT,
        /** Confirmed blocking decision reached from proctoring review. */
        PROCTORING,
        /** Manual admin/instructor override. */
        ADMIN,
        /** Instructor correction verdict (Manual Correction result workflow). */
        INSTRUCTOR,
        /** System-driven (backfill, reconciliation, bulk operation). */
        SYSTEM
    }
}