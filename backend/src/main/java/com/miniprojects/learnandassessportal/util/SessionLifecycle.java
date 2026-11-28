package com.miniprojects.learnandassessportal.util;

import com.miniprojects.learnandassessportal.model.ProctoringSession;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Set;

/**
 * The single derivation of "what is actually happening to this student right now".
 *
 * <p>Assessment Attendance, Live Streams, Slot Booked Students and the per-student report
 * all have to say the same thing about the same session, but they live in different
 * services that cannot inject each other (the proctoring service already depends on the
 * attendance service). Keeping the derivation here means there is exactly one place where
 * "temporarily disconnected" is defined, and it takes the heartbeat timeout as an input
 * instead of assuming a default.</p>
 *
 * <p>Everything is derived from data the backend owns — the session status, the recorded
 * termination reason and the server-side heartbeat clock — never from a flag the browser
 * sent.</p>
 */
public final class SessionLifecycle {

    /** Reasons that mean "the student walked out", not "the system or faculty closed it". */
    public static final Set<String> STUDENT_EXIT_REASONS = Set.of(
            "MANUAL_EXIT",
            "SESSION_LEFT",
            "BROWSER_CLOSED");

    /** Reasons that mean "the attempt was submitted for grading" — never an exit. */
    public static final Set<String> STUDENT_SUBMISSION_REASONS = Set.of(
            "SUBMITTED",
            "COMPLETED",
            "FINISHED");

    /**
     * Two missed client heartbeats (the client beats every 10s) is a real disconnection,
     * not a scheduling hiccup.
     */
    public static final long DISCONNECT_DETECTED_GAP_SECONDS = 20;

    private SessionLifecycle() {
    }

    /** Uppercase, separator-insensitive form used for policy-reason matching. */
    public static String normalizeReason(String reason) {
        if (reason == null) {
            return null;
        }
        String normalized = reason.trim().toUpperCase(Locale.ROOT)
                .replace('-', '_')
                .replace(' ', '_');
        return normalized.isBlank() ? null : normalized;
    }

    /**
     * Null-safe: accepts the reason in any case/separator style and never throws on a
     * null ({@link java.util.Set#of} collections reject {@code contains(null)}).
     */
    public static boolean isStudentExitReason(String normalizedReason) {
        String normalized = normalizeReason(normalizedReason);
        return normalized != null && STUDENT_EXIT_REASONS.contains(normalized);
    }

    /** The heartbeat gap that counts as "the client went away", capped by the policy. */
    public static long disconnectGapSeconds(int heartbeatTimeoutSeconds) {
        return heartbeatTimeoutSeconds > DISCONNECT_DETECTED_GAP_SECONDS
                ? DISCONNECT_DETECTED_GAP_SECONDS
                : Math.max(1, heartbeatTimeoutSeconds - 1);
    }

    /**
     * Checks whether a session status is terminal. Terminal sessions are permanently closed
     * and can NEVER transition back to any active status.
     */
    public static boolean isTerminalStatus(ProctoringSession.SessionStatus status) {
        return status != null && (
                status == ProctoringSession.SessionStatus.COMPLETED
                || status == ProctoringSession.SessionStatus.TERMINATED
                || status == ProctoringSession.SessionStatus.EXPIRED
                || status == ProctoringSession.SessionStatus.ABANDONED
                || status == ProctoringSession.SessionStatus.ENDED
                || status == ProctoringSession.SessionStatus.REJECTED
                || status == ProctoringSession.SessionStatus.INVALIDATED
        );
    }

    /**
     * Checks whether a session status is active (eligible for monitoring, heartbeats, or recovery).
     */
    public static boolean isActiveStatus(ProctoringSession.SessionStatus status) {
        return status != null && (
                status == ProctoringSession.SessionStatus.APPROVED
                || status == ProctoringSession.SessionStatus.IN_PROGRESS
                || status == ProctoringSession.SessionStatus.INTERRUPTED
                || status == ProctoringSession.SessionStatus.RECONNECTED
        );
    }

    /**
     * Centralized, server-authoritative validation for session status transitions.
     * Prevents invalid state jumps and strictly forbids reactivation of terminal sessions.
     */
    public static boolean isValidTransition(ProctoringSession.SessionStatus from, ProctoringSession.SessionStatus to) {
        if (from == null || to == null) {
            return false;
        }
        if (from == to) {
            return true; // Idempotent no-op
        }
        if (isTerminalStatus(from)) {
            // A terminal session can NEVER be reactivated or transitioned
            return false;
        }
        switch (from) {
            case APPROVED:
                return to == ProctoringSession.SessionStatus.IN_PROGRESS
                        || to == ProctoringSession.SessionStatus.ABANDONED
                        || to == ProctoringSession.SessionStatus.ENDED
                        || to == ProctoringSession.SessionStatus.EXPIRED
                        || to == ProctoringSession.SessionStatus.TERMINATED
                        || to == ProctoringSession.SessionStatus.REJECTED;
            case IN_PROGRESS:
                return to == ProctoringSession.SessionStatus.INTERRUPTED
                        || to == ProctoringSession.SessionStatus.RECONNECTED
                        || to == ProctoringSession.SessionStatus.COMPLETED
                        || to == ProctoringSession.SessionStatus.TERMINATED
                        || to == ProctoringSession.SessionStatus.EXPIRED
                        || to == ProctoringSession.SessionStatus.ABANDONED
                        || to == ProctoringSession.SessionStatus.ENDED
                        || to == ProctoringSession.SessionStatus.REJECTED
                        || to == ProctoringSession.SessionStatus.INVALIDATED;
            case INTERRUPTED:
                return to == ProctoringSession.SessionStatus.RECONNECTED
                        || to == ProctoringSession.SessionStatus.IN_PROGRESS
                        || to == ProctoringSession.SessionStatus.COMPLETED
                        || to == ProctoringSession.SessionStatus.TERMINATED
                        || to == ProctoringSession.SessionStatus.EXPIRED
                        || to == ProctoringSession.SessionStatus.ABANDONED
                        || to == ProctoringSession.SessionStatus.ENDED
                        || to == ProctoringSession.SessionStatus.REJECTED;
            case RECONNECTED:
                return to == ProctoringSession.SessionStatus.IN_PROGRESS
                        || to == ProctoringSession.SessionStatus.INTERRUPTED
                        || to == ProctoringSession.SessionStatus.COMPLETED
                        || to == ProctoringSession.SessionStatus.TERMINATED
                        || to == ProctoringSession.SessionStatus.EXPIRED
                        || to == ProctoringSession.SessionStatus.ABANDONED
                        || to == ProctoringSession.SessionStatus.ENDED
                        || to == ProctoringSession.SessionStatus.REJECTED;
            default:
                return false;
        }
    }

    /**
     * Connection truth for one session: {@code CONNECTED} / {@code DISCONNECTED} /
     * {@code ENDED} / {@code UNKNOWN}.
     *
     * <p>A student who closes the tab stops beating, so they read as DISCONNECTED until
     * the heartbeat timeout turns that into a termination. That gap is what makes a
     * temporary disconnection distinguishable from a confirmed exit.</p>
     */
    public static String connectionState(ProctoringSession.SessionStatus status,
            LocalDateTime lastHeartbeatAt, int heartbeatTimeoutSeconds, LocalDateTime now) {
        if (status == null) {
            return "UNKNOWN";
        }
        switch (status) {
            case APPROVED:
            case IN_PROGRESS:
            case INTERRUPTED:
            case RECONNECTED:
                break;
            default:
                return "ENDED";
        }
        if (status == ProctoringSession.SessionStatus.INTERRUPTED) {
            return "DISCONNECTED";
        }
        if (lastHeartbeatAt == null) {
            // Pre-stamped at creation: there is nothing to be stale against yet.
            return "CONNECTED";
        }
        long gapSeconds = Duration.between(lastHeartbeatAt, now).getSeconds();
        return gapSeconds >= disconnectGapSeconds(heartbeatTimeoutSeconds) ? "DISCONNECTED" : "CONNECTED";
    }

    /**
     * The instructor-visible lifecycle of a session.
     *
     * <p>The existing status model already carries READY ({@code APPROVED}), running
     * ({@code IN_PROGRESS}/{@code RECONNECTED}), finished ({@code COMPLETED}) and closed
     * ({@code TERMINATED}/{@code REJECTED}/{@code INVALIDATED}/{@code ENDED}). Two states
     * it could not express are derived here: {@code TEMPORARILY_DISCONNECTED} (alive but
     * silent) and {@code EXITED} (the student left on purpose).</p>
     */
    public static String lifecycleState(ProctoringSession.SessionStatus status,
            String rejectionReason, LocalDateTime lastHeartbeatAt,
            int heartbeatTimeoutSeconds, LocalDateTime now) {
        if (status == null) {
            return "UNKNOWN";
        }
        String reason = normalizeReason(rejectionReason);
        switch (status) {
            case APPROVED:
                return "READY_TO_START";
            case IN_PROGRESS:
                return "DISCONNECTED".equals(
                        connectionState(status, lastHeartbeatAt, heartbeatTimeoutSeconds, now))
                        ? "TEMPORARILY_DISCONNECTED" : "IN_PROGRESS";
            case INTERRUPTED:
                return "TEMPORARILY_DISCONNECTED";
            case RECONNECTED:
                return "DISCONNECTED".equals(
                        connectionState(status, lastHeartbeatAt, heartbeatTimeoutSeconds, now))
                        ? "TEMPORARILY_DISCONNECTED" : "RECONNECTED";
            case COMPLETED:
                return "COMPLETED";
            case EXPIRED:
                return "EXPIRED";
            case ABANDONED:
                return "ABANDONED";
            case ENDED:
                return isStudentExitReason(reason) ? "EXITED" : "ENDED";
            case TERMINATED:
                return isStudentExitReason(reason) ? "EXITED" : "TERMINATED";
            case REJECTED:
                return "REJECTED";
            case INVALIDATED:
                return "INVALIDATED";
            default:
                return status.name();
        }
    }

    /**
     * Lifecycle for a seat that has no proctoring session at all yet — the roll-call's
     * view of a student who has booked but not launched: {@code SCHEDULED},
     * {@code AWAITING_ATTENDANCE}, {@code READY_TO_START} or {@code EXPIRED}.
     *
     * @param markedPresent     the instructor's roll-call decision
     * @param slotEnded         whether the booked slot has already finished
     */
    public static String preSessionState(boolean markedPresent, boolean slotEnded) {
        if (slotEnded) {
            return "EXPIRED";
        }
        return markedPresent ? "READY_TO_START" : "AWAITING_ATTENDANCE";
    }
}
