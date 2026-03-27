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
    private Boolean codeReviewEligible;
    private String reviewStatus;
    private String instructorFeedback;
    private LocalDateTime completedAt;
    private List<QuestionSubmissionDetail> questionDetails;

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
