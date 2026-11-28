package com.miniprojects.learnandassessportal.dto.obe;

/**
 * Scalar view of a V095 {@code course_topics} row. Foreign keys are exposed as
 * scalar IDs only; no entity or relation is returned to Jackson.
 */
public record CourseTopicResponse(
        Long topicId,
        Integer courseId,
        Long levelId,
        String name,
        String description,
        Integer displayOrder,
        Boolean active
) {
}
