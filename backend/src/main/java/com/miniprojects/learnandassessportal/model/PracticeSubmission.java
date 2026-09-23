package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "practice_submissions")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PracticeSubmission {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long submissionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "problem_id", nullable = false)
    private PracticeProblem problem;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(columnDefinition = "LONGTEXT")
    private String sourceCode;

    private String language;

    @Column(columnDefinition = "TEXT")
    private String output;

    @Column(columnDefinition = "TEXT")
    private String error;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SubmissionStatus status;

    private Integer passedTestCases;
    private Integer totalTestCases;
    private Double score;

    private Double executionTime;
    private Long memoryUsage;
    private String errorType;

    @Builder.Default
    private LocalDateTime submittedAt = LocalDateTime.now();

    public enum SubmissionStatus {
        PENDING,
        RUNNING,
        ACCEPTED,
        WRONG_ANSWER,
        COMPILATION_ERROR,
        RUNTIME_ERROR,
        TIME_LIMIT_EXCEEDED,
        MEMORY_LIMIT_EXCEEDED,
        OUTPUT_LIMIT_EXCEEDED,
        SYSTEM_ERROR,
        PASSED,
        PARTIAL,
        FAILED,
        ERROR
    }
}
