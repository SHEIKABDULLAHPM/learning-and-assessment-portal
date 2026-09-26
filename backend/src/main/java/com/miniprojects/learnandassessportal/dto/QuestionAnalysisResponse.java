package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Instructor-facing, per-question aggregate for one assessment.
 *
 * <p>Derived entirely from the attempt/submission audit trail, never from the
 * booking rows, so the numbers survive the booking-slot retention sweep (V065) and
 * any booking cancellation or removal.
 *
 * <p>Population rules (deliberately explicit, because a randomised coding draw means
 * not every student is given every question):
 * <ul>
 *   <li>the <b>attempted</b> population is every student with at least one attempt;</li>
 *   <li>a student contributes through their <b>latest</b> attempt only, so reattempts
 *       never double-count and the graded attempt wins (same rule as
 *       {@code findForAssessmentLatestPerStudent});</li>
 *   <li><b>unanswered</b> is counted only against the questions that student was
 *       actually assigned, so a question that was never drawn for them is not
 *       reported as unanswered;</li>
 *   <li><b>cleared</b> means the submitted answer was fully correct
 *       ({@code PASSED}); anything else that was submitted counts as not cleared.</li>
 * </ul>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuestionAnalysisResponse {

    private Long assessmentId;
    private String assessmentTitle;
    private String courseTitle;

    /** Distinct students with at least one attempt on this assessment. */
    private Integer attemptedStudents;

    /** Questions in the assessment's own section/creation order. */
    private List<QuestionStat> questions;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuestionStat {
        private Long questionId;
        private String questionTitle;
        private String sectionName;
        private String difficulty;
        private Integer marks;

        /** Students this question was actually assigned to — the percentage denominator. */
        private Integer assignedCount;
        /** Assigned students who answered fully correctly. */
        private Integer clearedCount;
        /** Assigned students who submitted something that was not fully correct. */
        private Integer notClearedCount;
        /** Assigned students who never submitted this question. */
        private Integer unansweredCount;

        /** clearedCount / assignedCount as a percentage, rounded to 1dp; null when assignedCount is 0. */
        private Double clearedPercentage;
    }
}
