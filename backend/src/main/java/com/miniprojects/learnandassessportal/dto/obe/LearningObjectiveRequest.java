package com.miniprojects.learnandassessportal.dto.obe;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Create/update payload for a V095 {@code learning_objectives} row.
 *
 * <p>The course comes from the path. {@code topicId} and {@code bloomId} are
 * optional, but when supplied they must exist, be active, and — for a topic —
 * belong to the same course. V095 does not enforce that consistency itself.</p>
 */
public record LearningObjectiveRequest(
        @Size(max = 50) String code,
        @NotBlank @Size(max = 255) String title,
        String description,
        Long topicId,
        Long bloomId,
        Boolean active
) {
}
