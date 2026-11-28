package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * V095 {@code course_learning_outcomes} row. Foreign keys are scalar IDs so DTO
 * reads never expose a lazy entity graph. Phase 2 is read-only support.
 */
@Entity
@Table(name = "course_learning_outcomes", uniqueConstraints =
        @UniqueConstraint(name = "uq_course_clo_code", columnNames = {"course_id", "code"}),
        indexes = @Index(name = "idx_course_clos_course", columnList = "course_id"))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseLearningOutcome {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "clo_id")
    private Long cloId;

    @Column(name = "course_id", nullable = false)
    private Integer courseId;

    @Column(name = "code", nullable = false, length = 50)
    private String code;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "active", nullable = false)
    private Boolean active;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
