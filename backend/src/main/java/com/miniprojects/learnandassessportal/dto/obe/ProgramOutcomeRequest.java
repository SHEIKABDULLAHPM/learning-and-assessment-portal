package com.miniprojects.learnandassessportal.dto.obe;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Create/update payload for a V095 {@code program_outcomes} row.
 *
 * <p>{@code active} is optional: a create defaults to {@code true}, an update
 * keeps the current value when it is omitted.</p>
 */
public record ProgramOutcomeRequest(
        @NotBlank @Size(max = 50) String code,
        @NotBlank @Size(max = 255) String title,
        String description,
        Boolean active
) {
}
