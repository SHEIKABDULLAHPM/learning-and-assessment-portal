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
    private Boolean published;
    private Boolean codeReviewEligible;
    private String reviewStatus;
    private String instructorFeedback;
    private LocalDateTime completedAt;   // submission time
    private Long durationSeconds;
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
