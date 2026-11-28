package com.miniprojects.learnandassessportal.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.miniprojects.learnandassessportal.security.UrlEncryptionService;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * The student's CURRENT section-wise calculation, recomputed from persisted answers on
 * every call so the exam shell never shows a stale figure.
 *
 * <p>{@link #sections} reuses {@link AssessmentResultResponse.SectionResult} verbatim, and
 * {@link #overall} is aggregated from those very sections, so the live view and the final
 * result page are rendered from one identical structure. Both are produced by the same
 * pure scoring step the final submission uses, so a number shown during the exam is by
 * construction the number that will be persisted.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SectionProgressResponse {
    private Long assessmentId;

    @JsonProperty("encryptedId")
    public String getEncryptedId() {
        return UrlEncryptionService.encryptAssessmentStatic(this.assessmentId);
    }
    private Long attemptId;
    /** True once the attempt has been submitted and the result is final. */
    private Boolean submitted;

    /** Always true here: this payload is live in-exam progress, not a final result. */
    private Boolean live;

    /** Per-section calculation, in section order. Empty for a section-less assessment. */
    private List<AssessmentResultResponse.SectionResult> sections;

    /**
     * The assessment total, aggregated from the sections above (their maxima sum, their
     * scores sum) so the overall can never contradict the section cards.
     */
    private Overall overall;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Overall {
        private Integer totalQuestions;
        private Integer answeredQuestions;
        private Integer correctQuestions;
        private Integer wrongQuestions;
        private Integer unansweredQuestions;
        private Integer ungradedQuestions;
        private Double positiveMarks;
        private Double negativeMarks;
        private Double obtainedMarks;
        private Double maxMarks;
        private Double percentage;
        /** Assessment-level pass percentage, unchanged. */
        private Double passMarks;
        /**
         * Always null on this LIVE payload. The criterion is published so a student can
         * pace themselves, but the verdict is withheld: the exam is still in progress and
         * the number can still move. The final result is the only place a pass/fail is
         * decided.
         */
        private Boolean passed;
    }
}
