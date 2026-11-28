package com.miniprojects.learnandassessportal.dto.obe;

/**
 * Scalar view of a V095 {@code program_outcomes} row. No entity or relation is
 * exposed, so Jackson can never walk a lazy proxy.
 */
public record ProgramOutcomeResponse(
        Long poId,
        String code,
        String title,
        String description,
        Boolean active
) {
}
