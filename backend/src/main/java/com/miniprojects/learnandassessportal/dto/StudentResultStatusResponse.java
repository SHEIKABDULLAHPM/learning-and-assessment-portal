package com.miniprojects.learnandassessportal.dto;

import lombok.Data;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Lightweight, student-safe result status for the completion page.
 *
 * <p>Always returns 200 (even while a Manual Correction result is PENDING — the
 * heavyweight {@code getResult} 403s on unpublished results). Deliberately exposes
 * only top-level status/marks — never detailed answers, source code, or proctoring
 * details.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StudentResultStatusResponse {
    private boolean hasResult;
    private Long assessmentId;
    private String assessmentTitle;
    private Integer courseId;
    private Long levelId;
    private Integer levelNumber;
    private String resultVisibility;   // IMMEDIATE | MANUAL
    private String finalStatus;        // PENDING | CLEARED | NOT_CLEARED | BLOCKED
    private String verdictReason;      // instructor reason for a manual verdict
    private boolean published;
    private Double percentage;
    private boolean passed;
    private Integer passMarks;
    private boolean codeReviewEligible;
    private boolean codeReviewCriteriaEnabled;
    private boolean codeReviewCriteriaMet;
    private String codeReviewCriteriaFeedback;
    private String codeReviewRules;
    private Double codeReviewMinPercentage;
    private Double codeReviewMaxPercentage;
    private Boolean codeReviewRequireAllTests;
    private Boolean codeReviewRequireCleanCode;
    /** Result id, required by the student's code-review request call. */
    private Long resultId;
    /** PENDING | REVIEW_REQUESTED | REVIEWED */
    private String reviewStatus;
    /** The student's own review comment, echoed back so the page can show what they sent. */
    private String studentComment;
    /** The instructor's reply, shown only once the review has been answered. */
    private String instructorFeedback;
    private Integer attemptNumber;
    private Integer attemptLimit;
    private LocalDateTime completedAt;   // submission time
    /**
     * Per-section marks/status for multi-section assessments, mirroring the breakdown the
     * instructor report shows. Empty for single-section assessments or a result whose
     * attempt can no longer be resolved.
     */
    private List<AssessmentResultResponse.SectionResult> sectionResults;

    /**
     * The questions attended by the student in this assessment attempt, with their submitted code.
     */
    private List<AttendedQuestionDTO> attendedQuestions;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AttendedQuestionDTO {
        private Long questionId;
        private Integer questionNumber;
        private String questionTitle;
        private String language;
        private String sourceCode;
        private Integer totalPassed;
        private Integer totalTestCases;
        private Double score;
    }
}