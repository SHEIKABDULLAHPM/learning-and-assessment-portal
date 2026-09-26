package com.miniprojects.learnandassessportal.dto;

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
    }
}
