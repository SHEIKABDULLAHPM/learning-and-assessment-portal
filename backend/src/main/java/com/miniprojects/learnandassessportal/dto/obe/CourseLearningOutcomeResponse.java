package com.miniprojects.learnandassessportal.dto.obe;

/**
 * Scalar view of a V095 {@code course_learning_outcomes} row. The course ID is a
 * scalar; no entity or relation is exposed to Jackson.
 */
public record CourseLearningOutcomeResponse(
        Long cloId,
        Integer courseId,
        String code,
        String title,
        String description,
        Boolean active
) {
}
