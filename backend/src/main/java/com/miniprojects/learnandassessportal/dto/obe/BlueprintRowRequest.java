package com.miniprojects.learnandassessportal.dto.obe;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * One target row of a blueprint draft. {@code dimension} names the axis
 * ({@code DIFFICULTY}, {@code BLOOM}, {@code TOPIC}, {@code OBJECTIVE}); {@code refKey}
 * is the stable identifier within that axis and {@code refId} is the resolved
 * database id when the axis is taxonomy-backed.
 */
public record BlueprintRowRequest(
        @NotBlank @Size(max = 20) String dimension,
        Long refId,
        @NotBlank @Size(max = 120) String refKey,
        @Size(max = 255) String label,
        @Min(0) Integer targetCount,
        BigDecimal targetPercentage,
        @Min(0) Integer minCount,
        @Min(0) Integer maxCount,
        @Min(0) Integer displayOrder
) {
}
