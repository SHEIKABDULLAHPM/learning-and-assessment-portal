package com.miniprojects.learnandassessportal.dto.obe;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Create/update payload for a V095 {@code course_learning_outcomes} row. The
 * course comes from the path, never from the body, so a caller cannot move a
 * CLO between courses.
 */
public record CourseLearningOutcomeRequest(
        @NotBlank @Size(max = 50) String code,
        @NotBlank @Size(max = 255) String title,
        String description,
        Boolean active
) {
}
