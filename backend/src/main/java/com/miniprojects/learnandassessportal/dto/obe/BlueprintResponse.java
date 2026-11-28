package com.miniprojects.learnandassessportal.dto.obe;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Scalar view of one {@code assessment_blueprints} header plus its target rows.
 * {@code status} is {@code DRAFT}, {@code ACTIVE} or {@code ARCHIVED}.
 */
public record BlueprintResponse(
        Long blueprintId,
        Long assessmentId,
        Integer version,
        String status,
        String notes,
        Integer createdBy,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDateTime activatedAt,
        List<BlueprintRowResponse> rows
) {
}
