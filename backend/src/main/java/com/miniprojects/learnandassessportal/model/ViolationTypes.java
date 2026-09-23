package com.miniprojects.learnandassessportal.model;

/**
 * Canonical violation-type constants shared by the AI-engine ingest, media
 * watchdog, and instructor override paths. Stored as free-form strings on
 * {@link ProctoringViolation}: the AI engine emits its own type names and
 * instructors report free-form reasons, so an exhaustive enum would reject valid
 * data. These constants are the well-known types the backend itself creates
 * (and the engine-provided ones the monitor UI must render), spelled here so the
 * risk scoring, monitor renderer, and report agree on one spelling.
 */
public final class ViolationTypes {

    private ViolationTypes() {
        throw new UnsupportedOperationException("Constants class");
    }

    // ─── AI-engine frame/audio ingest (also emitted by the client media loop) ──
    public static final String NO_FACE_DETECTED = "NO_FACE_DETECTED";
    public static final String MULTIPLE_FACE_DETECTED = "MULTIPLE_FACE_DETECTED";
    public static final String IDENTITY_MISMATCH = "IDENTITY_MISMATCH";
    public static final String FACE_MISMATCH = "FACE_MISMATCH";
    public static final String SUSPICIOUS_OBJECT_DETECTED = "SUSPICIOUS_OBJECT_DETECTED";
    public static final String EXCESSIVE_NOISE = "EXCESSIVE_NOISE";
    public static final String AUDIO_VIOLATION_DETECTED = "AUDIO_VIOLATION_DETECTED";
    public static final String TAB_SWITCH_LIMIT_REACHED = "TAB_SWITCH_LIMIT_REACHED";

    // ─── Client-side / media watchdog ─────────────────────────────
    public static final String TAB_SWITCH_DETECTED = "TAB_SWITCH_DETECTED";
    public static final String FULLSCREEN_EXIT = "FULLSCREEN_EXIT";
    public static final String FULLSCREEN_EXIT_DETECTED = "FULLSCREEN_EXIT_DETECTED";
    public static final String CAMERA_DISCONNECTED = "CAMERA_DISCONNECTED";
    public static final String WEBCAM_DISCONNECTED = "WEBCAM_DISCONNECTED";
    public static final String SCREEN_SHARE_ENDED = "SCREEN_SHARE_ENDED";
    public static final String SCREEN_TRACK_ENDED = "SCREEN_TRACK_ENDED";
    public static final String INACTIVITY_TIMEOUT = "INACTIVITY_TIMEOUT";
    public static final String CONCURRENT_LOGIN_ATTEMPT = "CONCURRENT_LOGIN_ATTEMPT";

    // ─── Instructor actions / overrides (audit trail entries) ─────
    public static final String WARNING_INSTRUCTOR_MESSAGE = "WARNING_INSTRUCTOR_MESSAGE";
    /** Single override action in the redesigned flow (V062): the instructor let the
     *  student resume the SAME session + attempt (no new attempt, no counters). */
    public static final String INSTRUCTOR_RESUME = "INSTRUCTOR_RESUME";
    // Retired actions kept for rendering historical rows only (never written anymore):
    public static final String REATTEMPT_ALLOWED = "REATTEMPT_ALLOWED";
    public static final String KEEP_BLOCKED = "KEEP_BLOCKED";
}