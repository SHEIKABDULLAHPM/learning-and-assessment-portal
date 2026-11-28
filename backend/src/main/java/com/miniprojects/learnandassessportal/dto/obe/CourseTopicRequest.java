package com.miniprojects.learnandassessportal.dto.obe;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Create/update payload for a V095 {@code course_topics} row.
 *
 * <p>{@code levelId} is optional and must belong to the same course when set.
 * {@code displayOrder} defaults to "after the last topic" on create.</p>
 */
public record CourseTopicRequest(
        @NotBlank @Size(max = 255) String name,
        String description,
        Long levelId,
        @Min(1) Integer displayOrder,
        Boolean active
) {
}
