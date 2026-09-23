package com.miniprojects.learnandassessportal.dto;

import lombok.Data;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

/** One-shot instructor verdict on a Manual Correction result. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResultVerdictRequest {
    /** CLEARED | NOT_CLEARED | BLOCKED */
    private String decision;
    /** Optional reason; persisted in the level status history. */
    private String reason;
}