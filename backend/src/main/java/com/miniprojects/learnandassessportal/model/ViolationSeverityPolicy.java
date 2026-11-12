package com.miniprojects.learnandassessportal.model;

import java.util.Locale;
import java.util.Map;

/**
 * Server-side authority over the severity of a violation reported by the STUDENT's own
 * browser.
 *
 * <p><b>Why this exists.</b> The client-side security detectors (tab switch, multi-tab,
 * devtools, drag-drop of external content, recording tools, …) run in the student's
 * browser, so the request that reports an event is fully under the student's control.
 * The report used to carry both the type <em>and</em> the severity, and the server stored
 * the severity verbatim — a modified client could label a HIGH event LOW and quietly
 * soften its own risk score, counters and instructor report.</p>
 *
 * <p><b>The rule.</b> For every type this product emits, the server owns the canonical
 * severity (mirroring the detector configuration). The recorded severity is the
 * <em>higher</em> of the canonical value and the client's claim:</p>
 * <ul>
 *   <li>an honest client claims exactly the canonical value, so nothing changes;</li>
 *   <li>a client that tries to downgrade is held at the canonical value;</li>
 *   <li>a client that claims something higher only inflates its own record, which can
 *       never help it — so no suppression path exists in either direction.</li>
 * </ul>
 *
 * <p>Types the server does not know (a newer detector, or an AI-engine type arriving on a
 * path that is not HMAC-authenticated) keep the reported severity, which is the exact
 * behaviour that existed before this policy — so adding the policy cannot silently
 * re-grade an event it does not understand.</p>
 *
 * <p>This policy is applied to the STUDENT self-report path only. The AI engine's
 * {@code /violations/ingest} path is HMAC-authenticated and configuration-driven (its
 * severities come from the detector specs), so it remains the source of truth there.</p>
 */
public final class ViolationSeverityPolicy {

    /**
     * Canonical severity per normalized violation type. The keys mirror the client
     * detector configuration ({@code SECURITY_EVENT_CONFIG} in the secure-exam hook),
     * including the {@code WARNING_} prefix the client adds to warning-category events.
     */
    private static final Map<String, ViolationSeverity> CANONICAL = Map.ofEntries(
            // ── violation-category events ──
            Map.entry("TAB_SWITCH", ViolationSeverity.MEDIUM),
            Map.entry("MULTI_TAB", ViolationSeverity.HIGH),
            Map.entry("DEVTOOLS_OPEN", ViolationSeverity.MEDIUM),
            Map.entry("DRAG_DROP", ViolationSeverity.HIGH),
            Map.entry("RECORDING_TOOL", ViolationSeverity.HIGH),
            Map.entry("UNLOAD_ATTEMPT", ViolationSeverity.MEDIUM),
            // ── warning-category events (client prefixes WARNING_) ──
            Map.entry("WARNING_WINDOW_BLUR", ViolationSeverity.LOW),
            Map.entry("WARNING_FULLSCREEN_EXIT", ViolationSeverity.LOW),
            Map.entry("WARNING_DEVTOOLS", ViolationSeverity.LOW),
            Map.entry("WARNING_INACTIVITY_TIMEOUT", ViolationSeverity.MEDIUM),
            // ── control events (blocked action, still recorded) ──
            Map.entry("CLIPBOARD", ViolationSeverity.LOW),
            Map.entry("CONTEXTMENU", ViolationSeverity.LOW),
            Map.entry("KEYBOARD", ViolationSeverity.LOW),
            Map.entry("TEXT_SELECTION", ViolationSeverity.LOW)
    );

    private ViolationSeverityPolicy() {
    }

    /**
     * The severity to persist for a student-reported event: the higher of the canonical
     * severity for the type and the claim in the request.
     *
     * @param violationType the reported type (any case/separator style)
     * @param clientClaim   the severity the client reported, may be null/blank
     */
    public static ViolationSeverity resolve(String violationType, String clientClaim) {
        ViolationSeverity claimed = ViolationSeverity.from(clientClaim);
        ViolationSeverity canonical = canonicalFor(violationType);
        if (canonical == null) {
            return claimed;
        }
        return claimed.ordinal() >= canonical.ordinal() ? claimed : canonical;
    }

    /** Canonical severity for a known type, or {@code null} when the server has no opinion. */
    public static ViolationSeverity canonicalFor(String violationType) {
        if (violationType == null || violationType.isBlank()) {
            return null;
        }
        return CANONICAL.get(normalize(violationType));
    }

    /** Uppercase, separator-insensitive form used for matching. */
    static String normalize(String violationType) {
        return violationType.trim()
                .toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
    }
}
