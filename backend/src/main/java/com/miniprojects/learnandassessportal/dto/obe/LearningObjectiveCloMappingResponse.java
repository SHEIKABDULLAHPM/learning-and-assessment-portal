package com.miniprojects.learnandassessportal.dto.obe;

/**
 * Scalar view of a V095 {@code learning_objective_clo_mappings} row. Both
 * endpoints are scalar IDs; no entity or relation is exposed to Jackson.
 */
public record LearningObjectiveCloMappingResponse(
        Long mappingId,
        Long objectiveId,
        Long cloId
) {
}
