package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;

@Entity
@Table(name = "assessment_submissions", indexes = {
    @Index(name = "idx_submission_student", columnList = "student_id"),
    @Index(name = "idx_submission_assessment", columnList = "assessment_id"),
    @Index(name = "idx_submission_question", columnList = "question_id")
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

    /**
     * The question this answer belongs to. Nullable because when an instructor
     * deletes questions from an assessment that already has attempts, the answer
     * is DETACHED (kept for history) rather than cascade-deleted: {@code question}
     * becomes null and the question's display data is snapshotted into
     * {@link #questionSnapshot} so results/reports still render the answer.
     */
    @ManyToOne
    @JoinColumn(name = "question_id")
    @JsonIgnoreProperties({"testCases", "assessment"})
    private AssessmentQuestion question;

    /**
     * JSON snapshot of the question's display data (title, description,
     * difficulty, section, marks, options, sample I/O ...) captured at detach
     * time (instructor "delete all questions"). Null for normal submissions that
     * still reference their live question. Never exposed to students.
     */
    @Column(name = "question_snapshot", columnDefinition = "LONGTEXT")
    private String questionSnapshot;

    @ManyToOne
    @JoinColumn(name = "student_id", nullable = false)
    @JsonIgnoreProperties({"passwordHash", "accountStatus", "createdAt"})
    private User student;

    /**
     * The attempt this answer belongs to. Nullable for historical rows created
     * before V035; all new answers are scoped to exactly one attempt so a
     * reattempt can never mix prior-try data into scoring.
     */
    @ManyToOne
    @JoinColumn(name = "attempt_id")
    @JsonIgnoreProperties({"assessment", "student", "slot", "parentAttempt", "result", "questionSetJson"})
    private AssessmentAttempt attempt;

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
