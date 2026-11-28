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
 * V095 {@code course_topics} row. Foreign keys are scalar IDs, so a read can
 * never trigger lazy proxy serialization. Phase 2 is read-only support.
 */
@Entity
@Table(name = "course_topics", indexes = {
        @Index(name = "idx_course_topics_course", columnList = "course_id"),
        @Index(name = "idx_course_topics_level", columnList = "level_id")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseTopic {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "topic_id")
    private Long topicId;

    @Column(name = "course_id", nullable = false)
    private Integer courseId;

    @Column(name = "level_id")
    private Long levelId;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "display_order", nullable = false)
    private Integer displayOrder;

    @Column(name = "active", nullable = false)
    private Boolean active;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
