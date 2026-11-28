package com.miniprojects.learnandassessportal.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.miniprojects.learnandassessportal.security.UrlEncryptionService;
import lombok.Data;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentResultResponse {
    private Long resultId;
    private Long assessmentId;

    @JsonProperty("encryptedId")
    public String getEncryptedId() {
        return UrlEncryptionService.encryptAssessmentStatic(this.assessmentId);
    }
    private String assessmentTitle;
    private Double totalScore;
    private Double maxScore;
    private Double percentage;
    private Boolean passed;
    private Integer passMarks;
    private Integer attemptNumber;
    private Integer attemptLimit;
    private String resultVisibility;   // IMMEDIATE | MANUAL
    private String finalStatus;        // PENDING | CLEARED | NOT_CLEARED | BLOCKED
    private String verdictReason;      // instructor reason for a manual verdict
    private Boolean published;
    private Boolean codeReviewEligible;
    private String reviewStatus;
    /** The student's own code-review comment — what the instructor is answering. */
    private String studentComment;
    private String instructorFeedback;
    private LocalDateTime completedAt;   // submission time
    private Long durationSeconds;
    private Integer bookmarkedCount;
    private ExecutionSummary executionSummary;
    private ProctoringDetailsDto proctoring;
    private List<QuestionSubmissionDetail> questionDetails;
    /** Per-section result, in section order. Empty for an assessment with no sections. */
    private List<SectionResult> sectionResults;
    /**
     * Per-CATEGORY result, in the order the categories appear on the paper. The category is
     * the unit an instructor sets a passing criterion on, so it is also the unit a result
     * has to report.
     *
     * <p>Empty for an assessment with no sections. The numbers are the server's own
     * aggregate ({@code Σ obtained ÷ Σ maximum} over every question in that category) and
     * are deliberately NOT rounded here — formatting is the client's job.
     */
    private List<CategoryResult> categoryResults;
    /**
     * Derived overall grading status: {@code PASSED}, {@code FAILED}, {@code PENDING}
     * (required grading incomplete) or {@code NOT_ATTEMPTED} (nothing attempted).
     *
     * <p>Additive to {@link #finalStatus}, which remains the durable instructor verdict
     * (CLEARED / NOT_CLEARED / PENDING / BLOCKED). A paper with no category gating derives
     * PASSED/FAILED from the overall pass percentage exactly as before.
     */
    private String derivedStatus;
    /** True when at least one REQUIRED category criterion applies to a category in use. */
    private Boolean categoryGatingEnabled;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ExecutionSummary {
        private Integer totalQuestions;
        private Integer answeredQuestions;
        private Integer totalTestCases;
        private Integer passedTestCases;
        private Integer fullyPassed;
        private Integer partiallyPassed;
        private Integer failed;
        private Double accuracyPercent;
        // ── Result breakdown ────────────────────────────────────
        private Integer attempted;
        private Integer notAttempted;
        private Integer correct;
        private Integer wrong;
        private Integer bookmarked;
        private Double totalMarks;
        private Double correctMarks;
        private Double negativeMarks;
        private Double finalScore;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuestionSubmissionDetail {
        private Long questionId;
        private String questionTitle;
        private String difficulty;
        private String sourceCode;
        private String language;
        private Integer totalTestCases;
        private Integer totalPassed;
        private Double score;
        private String status;
        /** Max marks the question was worth, so a client can show "3 / 5" and not just "3". */
        private Integer marks;
    }

    /**
     * One section's result within a multi-section assessment.
     *
     * <p>A multi-section assessment is one assessment with multiple independently
     * configured sections, so its result is reported per section: the marks obtained and
     * percentage, the pass mark the student was actually held to, whether the section was
     * passed, how much of it was answered, its completion status, and the answers to the
     * questions in that section. Marks and pass marks are the EFFECTIVE values for the
     * section (its own configuration when set, otherwise the assessment-level value), so
     * a section configured differently from the assessment is reported against its own
     * numbers.
     *
     * <p>This is additive: the flat {@code questionDetails} list is still returned so every
     * existing client keeps working.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SectionResult {
        private Long sectionId;
        private String sectionTitle;
        private Integer displayOrder;
        private Double maxMarks;
        private Double obtainedMarks;
        private Double percentage;
        private Double passMarks;
        private Boolean passed;
        private Integer totalQuestions;
        private Integer answeredQuestions;
        /** NOT_STARTED | IN_PROGRESS | COMPLETED */
        private String status;
        private List<QuestionSubmissionDetail> questions;

        // ---- Section-wise scoring detail (additive; every existing consumer is
        // ---- unaffected). All of these are derived from THIS section's own
        // ---- questions, marks and configuration -- never from a sibling section.

        /** coding | mcq | linux \u2014 the format that drove this section's rules. */
        private String questionFormat;
        /** The marks each of this section's questions carries. */
        private Double marksPerQuestion;
        /** This section's own negative-marking percentage (falls back to the assessment's). */
        private Double negativeMarking;
        /**
         * How this section's maximum was arrived at:
         * CONFIGURED — the instructor declared the section's maxMarks;
         * AUTO_CALCULATED — marksPerQuestion x questionsPerAttempt;
         * DRAWN_SUM — the sum of the drawn, in-denominator question marks.
         */
        private String maxMarksSource;
        /** Marks earned by correct/partially-correct answers. */
        private Double positiveMarks;
        /** Marks deducted by wrong answers (a positive number, already deducted from obtainedMarks). */
        private Double negativeMarks;
        private Integer correctQuestions;
        private Integer wrongQuestions;
        private Integer unansweredQuestions;
        /** Answers awaiting manual review (Linux tasks that were never auto-evaluated). */
        private Integer ungradedQuestions;
    }
}
