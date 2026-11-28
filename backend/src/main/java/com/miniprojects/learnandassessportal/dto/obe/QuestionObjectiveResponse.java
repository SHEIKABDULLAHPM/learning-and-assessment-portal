package com.miniprojects.learnandassessportal.dto.obe;

/**
 * Scalar view of one {@code question_learning_objectives} tag, enriched with the
 * objective's code/title and Bloom level so a caller never needs a second read.
 */
public record QuestionObjectiveResponse(
        Long mappingId,
        Long questionId,
        Long objectiveId,
        String objectiveCode,
        String objectiveTitle,
        Long bloomId,
        String bloomCode
) {
}
