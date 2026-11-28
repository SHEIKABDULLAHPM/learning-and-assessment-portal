package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * V095 {@code learning_objectives} row. Foreign keys are scalar IDs, so a read
 * can never trigger lazy proxy serialization. Phase 2 is read-only support.
 */
@Entity
@Table(name = "learning_objectives", indexes = {
        @Index(name = "idx_learning_objectives_course", columnList = "course_id"),
        @Index(name = "idx_learning_objectives_topic", columnList = "topic_id"),
        @Index(name = "idx_learning_objectives_bloom", columnList = "bloom_id")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LearningObjective {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "objective_id")
    private Long objectiveId;

    @Column(name = "course_id", nullable = false)
    private Integer courseId;

    @Column(name = "topic_id")
    private Long topicId;

    @Column(name = "bloom_id")
    private Long bloomId;

    @Column(name = "code", length = 50)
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
