package com.miniprojects.learnandassessportal.model;

import java.util.Locale;

/**
 * Canonical severity levels for proctoring violations. The AI engine may emit
 * severities outside this set (forward compatibility), so the {@link #from(String)}
 * resolver never throws: unknown/blank values resolve to {@link #MEDIUM} and match
 * the historical default.
 */
public enum ViolationSeverity {
    LOW, MEDIUM, HIGH, CRITICAL;

    /**
     * Case-insensitive resolver. {@code null}/{@code blank} or unrecognized values
     * resolve to {@link #MEDIUM} (the historical default stored by the schema), so
     * AI-ingest payloads and instructor requests can never crash the normalization.
     */
    public static ViolationSeverity from(String value) {
        if (value == null || value.isBlank()) {
            return MEDIUM;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        try {
            return ViolationSeverity.valueOf(normalized);
        } catch (IllegalArgumentException e) {
            return MEDIUM;
        }
    }
}