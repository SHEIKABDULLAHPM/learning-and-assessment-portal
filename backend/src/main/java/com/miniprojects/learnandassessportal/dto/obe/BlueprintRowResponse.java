package com.miniprojects.learnandassessportal.dto.obe;

import java.math.BigDecimal;

/**
 * Scalar view of one {@code assessment_blueprint_rows} target row.
 */
public record BlueprintRowResponse(
        Long rowId,
        String dimension,
        Long refId,
        String refKey,
        String label,
        Integer targetCount,
        BigDecimal targetPercentage,
        Integer minCount,
        Integer maxCount,
        Integer displayOrder
) {
}
