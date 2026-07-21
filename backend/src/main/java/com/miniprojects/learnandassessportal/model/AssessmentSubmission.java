package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;

@Entity
@Table(name = "assessment_submissions", indexes = {
    @Index(name = "idx_submission_student", columnList = "student_id"),
    @Index(name = "idx_submission_assessment", columnList = "assessment_assessment_id"),
    @Index(name = "idx_submission_question", columnList = "question_question_id")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentSubmission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long submissionId;

    @ManyToOne
    @JoinColumn(name = "assessment_id", nullable = false)
    @JsonIgnoreProperties({"questions"})
    private Assessment assessment;

    @ManyToOne
    @JoinColumn(name = "question_id", nullable = false)
    @JsonIgnoreProperties({"testCases", "assessment"})
    private AssessmentQuestion question;

    @ManyToOne
    @JoinColumn(name = "student_id", nullable = false)
    @JsonIgnoreProperties({"passwordHash", "accountStatus", "createdAt"})
    private User student;

    @Column(columnDefinition = "LONGTEXT", nullable = false)
    private String sourceCode;

    @Column(nullable = false)
    private String language;

    @Column(nullable = false)
    @Builder.Default
    private Integer visibleTestsPassed = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer hiddenTestsPassed = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer totalTestCases = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer totalPassed = 0;

    @Column(nullable = false)
    @Builder.Default
    private Double score = 0.0;

    @Column(columnDefinition = "TEXT")
    private String output;

    @Column(columnDefinition = "TEXT")
    private String error;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private SubmissionStatus status = SubmissionStatus.PENDING;

    @Builder.Default
    private LocalDateTime submittedAt = LocalDateTime.now();

    public enum SubmissionStatus {
        PENDING, RUNNING, PASSED, PARTIAL, FAILED, ERROR
    }
}
