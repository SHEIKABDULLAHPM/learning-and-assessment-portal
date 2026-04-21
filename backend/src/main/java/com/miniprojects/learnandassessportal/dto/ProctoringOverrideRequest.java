package com.miniprojects.learnandassessportal.dto;

import lombok.Data;

@Data
public class ProctoringOverrideRequest {
    // Supported values: ALLOW_REATTEMPT, KEEP_BLOCKED, MARK_INVALID
    private String action;
    private String reason;
}
