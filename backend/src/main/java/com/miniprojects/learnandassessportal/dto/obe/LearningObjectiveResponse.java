package com.miniprojects.learnandassessportal.dto.obe;

/**
 * Scalar view of a V095 {@code learning_objectives} row. Course, topic and Bloom
 * references are scalar IDs only; no entity or relation is exposed to Jackson.
 */
public record LearningObjectiveResponse(
        Long objectiveId,
        Integer courseId,
        Long topicId,
        Long bloomId,
        String code,
        String title,
        String description,
        Boolean active
) {
}
