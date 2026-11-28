package com.miniprojects.learnandassessportal.dto.obe;

import java.util.List;

/**
 * Coverage report for an assessment's blueprint against the current question bank.
 *
 * <p>This is the only OBE report that reads <em>live</em> configuration rather than
 * frozen data, because it answers "can this paper be assembled as designed right
 * now?" — the bank, its tags and the blueprint are all current. Attainment never
 * uses this shape: it is frozen at grading time.</p>
 *
 * <p>{@code status} is the blueprint's own status ({@code ACTIVE}, {@code DRAFT},
 * {@code ARCHIVED}) or {@code NONE} when the paper has no blueprint at all.
 * {@code complete} is true only when every row's target is met by the bank.</p>
 */
public record BlueprintComplianceResponse(
        Long assessmentId,
        Long blueprintId,
        Integer blueprintVersion,
        String status,
        Integer bankQuestionCount,
        Integer taggedQuestionCount,
        Integer targetTotal,
        boolean complete,
        List<Row> rows
) {

    /**
     * One blueprint target row against the current bank.
     *
     * <p>{@code matchingCount} is the number of questions the shared
     * {@code BlueprintQuestionMatcher} would draw for this row, so compliance and
     * the actual draw can never disagree. {@code gap} is
     * {@code max(0, targetCount - matchingCount)}.</p>
     */
    public record Row(
            Long rowId,
            String dimension,
            Long refId,
            String refKey,
            String label,
            Integer targetCount,
            Integer minCount,
            Integer maxCount,
            Integer matchingCount,
            Integer gap,
            boolean satisfied
    ) {
    }
}
