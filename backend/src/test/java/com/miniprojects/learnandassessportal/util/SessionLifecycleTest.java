package com.miniprojects.learnandassessportal.util;

import com.miniprojects.learnandassessportal.model.ProctoringSession;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The lifecycle strings are the contract every monitoring view renders — the
 * roll-call sheet, Live Streams, Slot Booked Students and the student report — so the
 * derivation itself is pinned here rather than only being checked through one service.
 */
class SessionLifecycleTest {

    private static final int DEFAULT_TIMEOUT = 45;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 26, 10, 0, 0);

    // ─── Connection ──────────────────────────────────────────────

    @Test
    void aFreshHeartbeatIsConnected() {
        assertEquals("CONNECTED", SessionLifecycle.connectionState(
                ProctoringSession.SessionStatus.IN_PROGRESS, NOW.minusSeconds(5), DEFAULT_TIMEOUT, NOW));
    }

    @Test
    void twoMissedHeartbeatsReadAsDisconnected() {
        assertEquals("DISCONNECTED", SessionLifecycle.connectionState(
                ProctoringSession.SessionStatus.IN_PROGRESS, NOW.minusSeconds(30), DEFAULT_TIMEOUT, NOW));
    }

    @Test
    void anEndedSessionIsNeverConnected() {
        assertEquals("ENDED", SessionLifecycle.connectionState(
                ProctoringSession.SessionStatus.TERMINATED, null, DEFAULT_TIMEOUT, NOW));
        assertEquals("ENDED", SessionLifecycle.connectionState(
                ProctoringSession.SessionStatus.COMPLETED, NOW, DEFAULT_TIMEOUT, NOW));
    }

    @Test
    void aPreStampedSessionIsNotStale() {
        assertEquals("CONNECTED", SessionLifecycle.connectionState(
                ProctoringSession.SessionStatus.APPROVED, null, DEFAULT_TIMEOUT, NOW));
    }

    // ─── Lifecycle ───────────────────────────────────────────────

    @Test
    void liveAndSilentIsTemporarilyDisconnected() {
        assertEquals("TEMPORARILY_DISCONNECTED", SessionLifecycle.lifecycleState(
                ProctoringSession.SessionStatus.IN_PROGRESS, null,
                NOW.minusSeconds(40), DEFAULT_TIMEOUT, NOW));
    }

    @Test
    void liveAndBeatingIsInProgress() {
        assertEquals("IN_PROGRESS", SessionLifecycle.lifecycleState(
                ProctoringSession.SessionStatus.IN_PROGRESS, null,
                NOW.minusSeconds(3), DEFAULT_TIMEOUT, NOW));
    }

    @Test
    void aRecoveredSessionReadsAsReconnected() {
        assertEquals("RECONNECTED", SessionLifecycle.lifecycleState(
                ProctoringSession.SessionStatus.RECONNECTED, null,
                NOW.minusSeconds(3), DEFAULT_TIMEOUT, NOW));
    }

    @Test
    void aStudentExitIsNotTheSameAsASystemTermination() {
        assertEquals("EXITED", SessionLifecycle.lifecycleState(
                ProctoringSession.SessionStatus.TERMINATED, "MANUAL_EXIT",
                null, DEFAULT_TIMEOUT, NOW));
        assertEquals("EXITED", SessionLifecycle.lifecycleState(
                ProctoringSession.SessionStatus.ENDED, "SESSION_LEFT",
                null, DEFAULT_TIMEOUT, NOW));
        assertEquals("TERMINATED", SessionLifecycle.lifecycleState(
                ProctoringSession.SessionStatus.TERMINATED, "INACTIVITY_TIMEOUT",
                null, DEFAULT_TIMEOUT, NOW));
        assertEquals("TERMINATED", SessionLifecycle.lifecycleState(
                ProctoringSession.SessionStatus.TERMINATED, null,
                null, DEFAULT_TIMEOUT, NOW));
    }

    @Test
    void finishedSeatsReadAsCompletedAndReadySeatsAsReady() {
        assertEquals("COMPLETED", SessionLifecycle.lifecycleState(
                ProctoringSession.SessionStatus.COMPLETED, null, null, DEFAULT_TIMEOUT, NOW));
        assertEquals("READY_TO_START", SessionLifecycle.lifecycleState(
                ProctoringSession.SessionStatus.APPROVED, null, null, DEFAULT_TIMEOUT, NOW));
    }

    // ─── Seats with no session at all ────────────────────────────

    @Test
    void anUnmarkedSeatIsAwaitingAttendanceAndAMarkedOneIsReady() {
        assertEquals("AWAITING_ATTENDANCE", SessionLifecycle.preSessionState(false, false));
        assertEquals("READY_TO_START", SessionLifecycle.preSessionState(true, false));
    }

    @Test
    void aSeatWhoseSlotIsOverIsExpired() {
        assertEquals("EXPIRED", SessionLifecycle.preSessionState(false, true));
        assertEquals("EXPIRED", SessionLifecycle.preSessionState(true, true));
    }

    // ─── Helpers ─────────────────────────────────────────────────

    @Test
    void exitReasonsAreRecognisedSeparatelyFromSubmissions() {
        assertTrue(SessionLifecycle.isStudentExitReason("MANUAL_EXIT"));
        assertTrue(SessionLifecycle.isStudentExitReason("manual exit"));
        assertTrue(SessionLifecycle.isStudentExitReason("BROWSER_CLOSED"));
        assertFalse(SessionLifecycle.isStudentExitReason("INACTIVITY_TIMEOUT"));
        assertFalse(SessionLifecycle.isStudentExitReason(null));
        assertTrue(SessionLifecycle.STUDENT_SUBMISSION_REASONS.contains("SUBMITTED"));
    }

    @Test
    void theDisconnectGapIsTwoClientBeatsButNeverOutlivesThePolicy() {
        assertEquals(20, SessionLifecycle.disconnectGapSeconds(45));
        assertEquals(14, SessionLifecycle.disconnectGapSeconds(15));
        assertEquals(1, SessionLifecycle.disconnectGapSeconds(1));
    }
}
