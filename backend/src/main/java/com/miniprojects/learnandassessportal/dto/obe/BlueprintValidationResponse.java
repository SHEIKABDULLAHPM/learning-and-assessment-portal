package com.miniprojects.learnandassessportal.dto.obe;

import java.util.List;

/**
 * Result of validating a blueprint draft. {@code valid} is true only when
 * {@code errors} is empty; {@code warnings} are advisory and never block a save.
 */
public record BlueprintValidationResponse(
        boolean valid,
        List<String> errors,
        List<String> warnings
) {
}
