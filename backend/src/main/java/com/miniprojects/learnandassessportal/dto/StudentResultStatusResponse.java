package com.miniprojects.learnandassessportal.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.miniprojects.learnandassessportal.security.UrlEncryptionService;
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
 * events. The one proctoring field it carries is the retention disclosure
 * ({@code evidenceNotice}), which states only that evidence was removed under the
 * retention policy; no event, type, severity or screenshot is revealed.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StudentResultStatusResponse {
    private boolean hasResult;
    private Long assessmentId;

    @JsonProperty("encryptedId")
    public String getEncryptedId() {
        return UrlEncryptionService.encryptAssessmentStatic(this.assessmentId);
    }

    private String assessmentTitle;
    private Integer courseId;

    @JsonProperty("encryptedCourseId")
    public String getEncryptedCourseId() {
        return UrlEncryptionService.encryptCourseStatic(this.courseId);
    }
    private Long levelId;
    private Integer levelNumber;
    private String resultVisibility;   // IMMEDIATE | MANUAL
    private String finalStatus;        // PENDING | CLEARED | NOT_CLEARED | BLOCKED
    private String verdictReason;      // instructor reason for a manual verdict
    private boolean published;
    private Double percentage;
    private Double totalScore;
    private Double maxScore;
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
    /**
     * The status of the student's most recent attempt
     * (CREATED | ELIGIBLE | STARTED | IN_PROGRESS | SUBMITTED | EVALUATING |
     * COMPLETED | TERMINATED | INVALIDATED | ...).
     *
     * <p>Lets the result page tell the student WHY there is no result (for
     * example "terminated by the instructor") instead of the generic
     * "Result Not Found - you may not have completed this assessment yet",
     * which was actively misleading after a proctoring termination.</p>
     */
    private String attemptStatus;
    private LocalDateTime completedAt;   // submission time
    /**
     * Retention disclosure - set only once the proctoring evidence for this student's
     * session has actually been removed by the retention sweep (stripped payloads or a
     * purged session). Null while the evidence is intact, so the page never claims an
     * expiry that has not happened. The only proctoring field here: the event list,
     * screenshots and per-event details stay out of this lightweight payload.
     */
    private String evidenceNotice;
    /**
     * Per-section marks/status for multi-section assessments, mirroring the breakdown the
     * instructor report shows. Empty for single-section assessments or a result whose
     * attempt can no longer be resolved.
     */
    private List<AssessmentResultResponse.SectionResult> sectionResults;

    /**
     * Per-CATEGORY marks, required percentage and status (PASSED / FAILED / PENDING /
     * NOT_ATTEMPTED / NOT_APPLICABLE / NOT_REQUIRED), so the completion page can show what
     * each category required and how the student did in it. Redacted (empty) while a Manual
     * Correction result is unpublished — the same gate as the section cards and the
     * percentage.
     */
    private List<CategoryResult> categoryResults;
    /**
     * Derived overall grading status (PASSED / FAILED / PENDING / NOT_ATTEMPTED). Null while
     * an unpublished Manual Correction result must not reveal a verdict.
     */
    private String derivedStatus;
    /** True when at least one REQUIRED category criterion applies to a category in use. */
    private Boolean categoryGatingEnabled;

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