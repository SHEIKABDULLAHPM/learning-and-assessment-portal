package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Server-persisted lesson completion for a student. One row per (user, lesson);
 * the unique constraint makes toggling idempotent. The course player previously
 * kept this state in localStorage only; this table is the source of truth, with
 * localStorage retained as an offline fallback.
 */
@Entity
@Table(name = "lesson_progress", uniqueConstraints = {
    @UniqueConstraint(name = "uq_lesson_progress_user_lesson", columnNames = {"user_id", "lesson_id"})
}, indexes = {
    @Index(name = "idx_lesson_progress_user", columnList = "user_id"),
    @Index(name = "idx_lesson_progress_lesson", columnList = "lesson_id")
})
public class LessonProgress {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    @JsonIgnoreProperties({"passwordHash", "accountStatus", "createdAt"})
    private User student;

    @ManyToOne
    @JoinColumn(name = "lesson_id", nullable = false)
    @JsonIgnoreProperties({"module"})
    private Lesson lesson;

    @Column(nullable = false)
    private LocalDateTime completedAt = LocalDateTime.now();

    public LessonProgress() {}

    public LessonProgress(User student, Lesson lesson) {
        this.student = student;
        this.lesson = lesson;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public User getStudent() { return student; }
    public void setStudent(User student) { this.student = student; }

    public Lesson getLesson() { return lesson; }
    public void setLesson(Lesson lesson) { this.lesson = lesson; }

    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }
}
