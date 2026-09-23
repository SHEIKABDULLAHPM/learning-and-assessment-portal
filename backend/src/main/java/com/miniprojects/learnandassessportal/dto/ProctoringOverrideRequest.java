package com.miniprojects.learnandassessportal.dto;

import lombok.Data;

/**
 * Instructor override request (V062 redesign). The override action is fixed to a
 * single RESUME (same session + attempt, reason recorded for the audit trail) —
 * the legacy action enum (ALLOW_REATTEMPT / MARK_INVALID / KEEP_BLOCKED) is gone.
 */
@Data
public class ProctoringOverrideRequest {
    private String reason;
}