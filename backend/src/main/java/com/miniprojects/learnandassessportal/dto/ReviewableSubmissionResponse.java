package com.miniprojects.learnandassessportal.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * Instructor-facing summary of a student result that is eligible for code
 * review. Flattens the result + assessment + student relations and carries the
 * student's latest per-question submissions so the review page can render the
 * actual code without exposing hidden test cases.
 */
@Data
@Builder
public class ReviewableSubmissionResponse {

    private Long resultId;
    private Double totalScore;
    private Double maxScore;
    private Double percentage;
    private String reviewStatus;
    private String studentComment;
    private String instructorFeedback;
    private String completedAt;
    private Boolean codeReviewEligible;
    private String codeReviewCriteriaFeedback;

    private Long assessmentId;
    private String assessmentTitle;
    private Integer studentUserId;
    private String studentName;
    private String studentEmail;

    private List<ReviewQuestionSubmission> submissions;

    @Data
    @Builder
    public static class ReviewQuestionSubmission {
        private Long questionId;
        private String questionTitle;
        private String language;
        private String sourceCode;
        private Integer totalTestCases;
        private Integer totalPassed;
    }
}
