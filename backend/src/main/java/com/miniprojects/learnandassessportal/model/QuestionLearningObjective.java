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
 * V096 {@code question_learning_objectives} row: a question tagged with the
 * learning objective(s) it measures. Scalar FKs only, so a read never triggers a
 * lazy proxy. Tagging is opt-in — an untagged paper keeps legacy behaviour.
 */
@Entity
@Table(name = "question_learning_objectives", uniqueConstraints =
        @UniqueConstraint(name = "uq_question_objective", columnNames = {"question_id", "objective_id"}),
        indexes = @Index(name = "idx_question_objectives_objective", columnList = "objective_id"))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuestionLearningObjective {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "mapping_id")
    private Long mappingId;

    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Column(name = "objective_id", nullable = false)
    private Long objectiveId;

    @Column(name = "created_at")
    private LocalDateTime createdAt;
}
