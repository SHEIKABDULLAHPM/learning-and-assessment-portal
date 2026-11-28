package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "evaluation_rubric_scores", uniqueConstraints =
        @UniqueConstraint(name = "uq_rubric_attempt_question", columnNames = {"attempt_id", "question_id"}),
        indexes = @Index(name = "idx_rubric_attempt", columnList = "attempt_id"))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EvaluationRubricScore {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "rubric_score_id")
    private Long rubricScoreId;

    @Column(name = "attempt_id", nullable = false)
    private Long attemptId;

    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Column(name = "awarded_marks", nullable = false)
    private Double awardedMarks;

    @Column(name = "max_marks", nullable = false)
    private Double maxMarks;

    @Column(name = "feedback", columnDefinition = "TEXT")
    private String feedback;

    @Column(name = "criteria_breakdown_json", columnDefinition = "LONGTEXT")
    private String criteriaBreakdownJson;

    @Column(name = "graded_by")
    private Integer gradedBy;

    @Column(name = "graded_at")
    private LocalDateTime gradedAt;
}

