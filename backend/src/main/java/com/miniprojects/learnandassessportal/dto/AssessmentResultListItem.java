package com.miniprojects.learnandassessportal.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.miniprojects.learnandassessportal.security.UrlEncryptionService;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * One student's graded outcome for an assessment, as listed on the
 * "section-wise results" screen.
 *
 * <p>This exists because the listing endpoint used to return the raw
 * {@code AssessmentResult} ENTITY, which carries no section data at all. An admin
 * opening "View Section-wise Result" therefore had nothing per-section to render and
 * the action could not work. Rather than invent a second scoring path, this DTO
 * reuses the SAME {@link AssessmentResultResponse} — built by the same
 * {@code buildResultResponse} the student result and the student report use — so the
 * section cards, the overall figures and the per-question answers on this screen are
 * literally the ones the student's own result page shows. There is exactly one
 * scoring implementation.
 *
 * <p>Everything is scoped to ONE attempt: the attempt the graded result belongs to.
 * A reattempt cannot bleed another attempt's questions or answers into this row.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentResultListItem {

    private Long resultId;
    private Long assessmentId;

    @JsonProperty("encryptedId")
    public String getEncryptedId() {
        return UrlEncryptionService.encryptAssessmentStatic(this.assessmentId);
    }
    private String assessmentTitle;

    private Integer studentId;
    private String studentName;
    private String studentEmail;
    private String rollNumber;

    /** The attempt this result was graded from, or null for a legacy result with no attempt row. */
    private Long attemptId;
    private Integer attemptNumber;

    // ---- Overall result (aggregated from the section results, never independent) ----
    private Double totalScore;
    private Double maxScore;
    private Double percentage;
    private Boolean passed;
    private Integer passMarks;
    private String finalStatus;
    private String verdictReason;
    private Boolean published;
    private String reviewStatus;
    private String resultVisibility;
    private Integer attemptLimit;
    private String completedAt;

    /**
     * One entry per assessment section, in section order. Sections the student was not
     * served any question from are still listed (as NOT_STARTED) rather than dropped, so
     * a two-section paper never renders as a single-section one.
     */
    private List<AssessmentResultResponse.SectionResult> sectionResults;

    /** Counts of sections, for the summary strip. */
    private Integer sectionCount;
    private Integer sectionsPassed;
}
