package com.miniprojects.learnandassessportal.dto.obe;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * The frozen OBE picture for one graded attempt.
 *
 * <p>This is BOTH the stored shape of {@code assessment_obe_snapshots.obe_json} and
 * the response body of the attainment endpoints, so what a report shows is exactly
 * what was frozen at grading time — a later taxonomy edit, re-tag or blueprint
 * change can never rewrite it.</p>
 *
 * <p>{@code status} is {@code AVAILABLE} when a frozen question set existed and
 * outcomes could be measured, {@code LEGACY} when the paper had no frozen set (so
 * attainment is unknown by design) and {@code NOT_CONFIGURED} when the assessment
 * is not opted in at all. Legacy papers never receive a snapshot row, so their
 * behaviour and payloads stay byte-identical.</p>
 *
 * <p>Every threshold is recorded explicitly: {@code thresholdPercentage} is the
 * assessment's own configured pass percentage and {@code thresholdSource} names
 * where it came from. No attainment threshold is invented at read time.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ObeAttainmentPayload {

    public static final String STATUS_AVAILABLE = "AVAILABLE";
    public static final String STATUS_LEGACY = "LEGACY";
    public static final String STATUS_NOT_CONFIGURED = "NOT_CONFIGURED";

    /** FORMAT version of this payload — not the blueprint or taxonomy version. */
    private Integer version;
    private LocalDateTime capturedAt;
    private Long assessmentId;
    private Long blueprintId;
    private Integer blueprintVersion;
    /** True only when the attempt carried a frozen question set at grading time. */
    private Boolean frozenQuestionSet;
    private String status;
    private Integer thresholdPercentage;
    private String thresholdSource;
    /**
     * Always {@code false} today: CLO-to-PO weights are recorded for review but are
     * never applied to marks, because V095 does not define a normalisation policy.
     */
    private Boolean weightsApplied;
    private String policy;
    /** Frozen per-question tagging and marks; empty on an aggregate read. */
    private List<QuestionTagRow> questions;
    private List<AttainmentRow> objectives;
    private List<AttainmentRow> clos;
    private List<AttainmentRow> pos;
    private List<AttainmentRow> blooms;
    private List<AttainmentRow> topics;

    /** One frozen question: its objective tags and the marks the scoring engine awarded. */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuestionTagRow {
        private Long questionId;
        private List<Long> objectiveIds;
        private Double obtainedMarks;
        private Double maxMarks;
        /** False when the scoring engine excluded the question from the denominator. */
        private Boolean countedInDenominator;
        private String outcome;
    }

    /**
     * One outcome's frozen attainment. {@code obtainedMarks} is the sum of the net
     * marks of the questions assessing the outcome and {@code maxMarks} the sum of
     * their maximum marks, so {@code percentage} is directly comparable and is never
     * an average of averages.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AttainmentRow {
        private Long id;
        private String code;
        private String title;
        private List<Long> cloIds;
        private List<Long> poIds;
        private Long bloomId;
        private String bloomCode;
        private Integer bloomLevelOrder;
        private Long topicId;
        private String topicName;
        private Double obtainedMarks;
        private Double maxMarks;
        private Double percentage;
        private Integer questionCount;
        private Integer gradedCount;
        private Integer ungradedCount;
        private Integer unansweredCount;
        private String status;
    }
}
