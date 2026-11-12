package com.miniprojects.learnandassessportal.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The student's browser reports its own security events, so the report must not decide how
 * serious the event was. The policy raises the recorded severity to the canonical value and
 * never lowers an honest report.
 */
class ViolationSeverityPolicyTest {

    @Test
    void aDowngradedClaimIsRaisedToTheCanonicalSeverity() {
        // The bypass this closes: a modified client reporting a HIGH multi-tab event as LOW.
        assertEquals(ViolationSeverity.HIGH, ViolationSeverityPolicy.resolve("MULTI_TAB", "LOW"));
        assertEquals(ViolationSeverity.MEDIUM, ViolationSeverityPolicy.resolve("TAB_SWITCH", "LOW"));
        assertEquals(ViolationSeverity.HIGH, ViolationSeverityPolicy.resolve("DRAG_DROP", "LOW"));
        assertEquals(ViolationSeverity.HIGH, ViolationSeverityPolicy.resolve("RECORDING_TOOL", "LOW"));
    }

    @Test
    void anHonestClientIsUnchanged() {
        assertEquals(ViolationSeverity.MEDIUM, ViolationSeverityPolicy.resolve("TAB_SWITCH", "MEDIUM"));
        assertEquals(ViolationSeverity.HIGH, ViolationSeverityPolicy.resolve("MULTI_TAB", "HIGH"));
        assertEquals(ViolationSeverity.LOW, ViolationSeverityPolicy.resolve("WARNING_WINDOW_BLUR", "LOW"));
        assertEquals(ViolationSeverity.LOW, ViolationSeverityPolicy.resolve("CLIPBOARD", "LOW"));
        assertEquals(ViolationSeverity.MEDIUM, ViolationSeverityPolicy.resolve("WARNING_INACTIVITY_TIMEOUT", "MEDIUM"));
    }

    @Test
    void anInflatedClaimIsKeptBecauseItCanOnlyHurtTheClaimant() {
        assertEquals(ViolationSeverity.CRITICAL, ViolationSeverityPolicy.resolve("TAB_SWITCH", "CRITICAL"));
    }

    @Test
    void anUnknownTypeKeepsTheReportedSeveritySoNothingIsReGraded() {
        // A newer detector, or an AI-engine type arriving on a non-HMAC path, must behave
        // exactly as it did before this policy existed.
        assertNull(ViolationSeverityPolicy.canonicalFor("SOME_FUTURE_DETECTOR"));
        assertEquals(ViolationSeverity.LOW, ViolationSeverityPolicy.resolve("SOME_FUTURE_DETECTOR", "LOW"));
        assertEquals(ViolationSeverity.HIGH, ViolationSeverityPolicy.resolve("SOME_FUTURE_DETECTOR", "HIGH"));
    }

    @Test
    void aMissingClaimFallsBackToTheHistoricalMediumDefault() {
        assertEquals(ViolationSeverity.MEDIUM, ViolationSeverityPolicy.resolve("SOME_FUTURE_DETECTOR", null));
        assertEquals(ViolationSeverity.MEDIUM, ViolationSeverityPolicy.resolve("SOME_FUTURE_DETECTOR", "  "));
        assertEquals(ViolationSeverity.MEDIUM, ViolationSeverityPolicy.resolve(null, "nonsense"));
    }

    @Test
    void typeMatchingIsCaseAndSeparatorInsensitive() {
        assertEquals(ViolationSeverity.MEDIUM, ViolationSeverityPolicy.canonicalFor("tab-switch"));
        assertEquals(ViolationSeverity.MEDIUM, ViolationSeverityPolicy.canonicalFor("tab switch"));
        assertEquals(ViolationSeverity.MEDIUM, ViolationSeverityPolicy.canonicalFor("  Tab_Switch  "));
        assertEquals(ViolationSeverity.LOW, ViolationSeverityPolicy.canonicalFor("warning/window-blur"));
        assertEquals(ViolationSeverity.HIGH, ViolationSeverityPolicy.canonicalFor("multi--tab"));
    }
}
