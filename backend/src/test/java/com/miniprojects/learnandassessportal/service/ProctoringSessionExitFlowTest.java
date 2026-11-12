package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.EndProctoringSessionResponse;
import com.miniprojects.learnandassessportal.dto.HeartbeatRequest;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The three end-flows that used to share one code path, plus the reconnect transition
 * that nothing ever wrote.
 *
 * <p>Before this, {@code POST /sessions/{id}/end} marked an exam still running as
 * COMPLETED without grading it, never recorded WHY a session ended, was not idempotent,
 * and {@code SessionStatus.RECONNECTED} was unreachable — so the instructor could not
 * tell an exit from a temporary disconnection.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProctoringSessionExitFlowTest {

    private static final String SESSION_ID = "sess-exit-1";
    private static final String STUDENT_EMAIL = "student0001@test.com";

    @Mock private ProctoringSessionRepository sessionRepository;
    @Mock private ProctoringViolationRepository violationRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private UserRepository userRepository;
    @Mock private FrameCacheService frameCacheService;
    @Mock private AuditLogService auditLogService;
    @Mock private AuthorizationPolicyService authorizationPolicyService;
    @Mock private AssessmentAttendanceService assessmentAttendanceService;
    @Mock private AssessmentService assessmentService;
    @Mock private AiCapacityService aiCapacityService;
    @Mock private ExecutionSchedulerService executionSchedulerService;
    @Mock private SimpMessagingTemplate messagingTemplate;

    @InjectMocks private ProctoringService proctoringService;

    private User student() {
        return User.builder().userId(5210).email(STUDENT_EMAIL)
                .fullName("Student 0001").role(User.Role.STUDENT).build();
    }

    private Assessment assessment() {
        Assessment a = new Assessment();
        a.setAssessmentId(6098L);
        a.setTitle("Exit flow test");
        a.setDurationMinutes(60);
        return a;
    }

    private ProctoringSession session(ProctoringSession.SessionStatus status) {
        return ProctoringSession.builder()
                .sessionId(SESSION_ID)
                .status(status)
                .assessment(assessment())
                .student(student())
                .startedAt(LocalDateTime.now().minusMinutes(20))
                .lastHeartbeatAt(LocalDateTime.now())
                .build();
    }

    private AssessmentAttempt attempt(AssessmentAttempt.AttemptStatus status) {
        return AssessmentAttempt.builder()
                .attemptId(11L)
                .attemptNumber(1)
                .status(status)
                .assessment(assessment())
                .student(student())
                .build();
    }

    private void stubSession(ProctoringSession session) {
        when(userRepository.findByEmail(STUDENT_EMAIL)).thenReturn(Optional.of(student()));
        when(sessionRepository.findBySessionId(SESSION_ID)).thenReturn(Optional.of(session));
        when(sessionRepository.save(any(ProctoringSession.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    // ─── 1. Confirmed exit mid-exam ──────────────────────────────

    @Test
    void aConfirmedExitAppliesTheConfiguredRulesInsteadOfClaimingCompletion() {
        ProctoringSession session = session(ProctoringSession.SessionStatus.IN_PROGRESS);
        stubSession(session);
        AssessmentAttempt attempt = attempt(AssessmentAttempt.AttemptStatus.IN_PROGRESS);
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                6098L, 5210)).thenReturn(Optional.of(attempt));

        EndProctoringSessionResponse response =
                proctoringService.endSessionByStudent(SESSION_ID, STUDENT_EMAIL, "MANUAL_EXIT");

        assertEquals("TERMINATED", response.getStatus());
        assertEquals(ProctoringSession.SessionStatus.TERMINATED, session.getStatus());
        assertEquals("MANUAL_EXIT", session.getRejectionReason());
        assertEquals("MANUAL_EXIT", session.getTerminationReasonFinal());
        assertNotNull(session.getEndedAt());
        assertNull(session.getSessionTokenHash());
        // The attempt is closed with the exit, so a later POST /finish cannot grade an
        // exam the student already walked out of.
        assertEquals(AssessmentAttempt.AttemptStatus.TERMINATED, attempt.getStatus());
        // An exit must never be recorded as a normal submission.
        assertTrue(!"COMPLETED".equals(response.getStatus()));
    }

    @Test
    void aReconnectSessionCanBeExitedTheSameWay() {
        // RECONNECTED is a live state too; the old code fell through every branch, left
        // the status untouched and only cleared the token — a session that looked live
        // but could never heartbeat again.
        ProctoringSession session = session(ProctoringSession.SessionStatus.RECONNECTED);
        stubSession(session);
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                6098L, 5210)).thenReturn(Optional.of(attempt(AssessmentAttempt.AttemptStatus.IN_PROGRESS)));

        EndProctoringSessionResponse response =
                proctoringService.endSessionByStudent(SESSION_ID, STUDENT_EMAIL, "MANUAL_EXIT");

        assertEquals("TERMINATED", response.getStatus());
        assertEquals(ProctoringSession.SessionStatus.TERMINATED, session.getStatus());
    }

    // ─── 2. Duplicate exit requests ──────────────────────────────

    @Test
    void aSecondExitRequestChangesNothing() {
        ProctoringSession session = session(ProctoringSession.SessionStatus.IN_PROGRESS);
        stubSession(session);
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                6098L, 5210)).thenReturn(Optional.of(attempt(AssessmentAttempt.AttemptStatus.IN_PROGRESS)));

        EndProctoringSessionResponse first =
                proctoringService.endSessionByStudent(SESSION_ID, STUDENT_EMAIL, "MANUAL_EXIT");
        LocalDateTime endedAt = session.getEndedAt();
        String reason = session.getRejectionReason();

        EndProctoringSessionResponse second =
                proctoringService.endSessionByStudent(SESSION_ID, STUDENT_EMAIL, "MANUAL_EXIT");

        assertEquals(first.getStatus(), second.getStatus());
        assertEquals(endedAt, session.getEndedAt());
        assertEquals(reason, session.getRejectionReason());
    }

    // ─── 3. Normal submission still completes ────────────────────

    @Test
    void aSubmissionStillClosesTheSessionAsCompleted() {
        ProctoringSession session = session(ProctoringSession.SessionStatus.IN_PROGRESS);
        stubSession(session);
        AssessmentAttempt attempt = attempt(AssessmentAttempt.AttemptStatus.COMPLETED);
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                6098L, 5210)).thenReturn(Optional.of(attempt));

        EndProctoringSessionResponse response =
                proctoringService.endSessionByStudent(SESSION_ID, STUDENT_EMAIL, "SUBMITTED");

        assertEquals("COMPLETED", response.getStatus());
        assertEquals(ProctoringSession.SessionStatus.COMPLETED, session.getStatus());
        assertNull(session.getRejectionReason());
        assertEquals(AssessmentAttempt.AttemptStatus.COMPLETED, attempt.getStatus());
        // Grading already happened; the end call must not touch it.
        verify(assessmentService, never()).finishTerminatedAttemptAsync(any(), any());
    }

    @Test
    void theLegacyNoReasonCallerKeepsTheHistoricalBehaviour() {
        ProctoringSession session = session(ProctoringSession.SessionStatus.IN_PROGRESS);
        stubSession(session);

        EndProctoringSessionResponse response =
                proctoringService.endSessionByStudent(SESSION_ID, STUDENT_EMAIL);

        assertEquals("COMPLETED", response.getStatus());
        assertEquals(ProctoringSession.SessionStatus.COMPLETED, session.getStatus());
    }

    // ─── 4. Leaving before the exam ever started ─────────────────

    @Test
    void leavingTheReadyScreenEndsTheSessionWithoutTouchingTheAttempt() {
        ProctoringSession session = session(ProctoringSession.SessionStatus.APPROVED);
        stubSession(session);
        AssessmentAttempt attempt = attempt(AssessmentAttempt.AttemptStatus.IN_PROGRESS);
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                6098L, 5210)).thenReturn(Optional.of(attempt));

        EndProctoringSessionResponse response =
                proctoringService.endSessionByStudent(SESSION_ID, STUDENT_EMAIL, "MANUAL_EXIT");

        assertEquals("ENDED", response.getStatus());
        assertEquals(ProctoringSession.SessionStatus.ENDED, session.getStatus());
        // Nothing was ever sat: the attempt keeps its state and the reason is still
        // recorded (the old code wrote TERMINATED with a null reason, indistinguishable
        // from an instructor termination in every report).
        assertEquals(AssessmentAttempt.AttemptStatus.IN_PROGRESS, attempt.getStatus());
        assertEquals("MANUAL_EXIT", session.getRejectionReason());
    }

    // ─── 5. Reconnect is now reachable ───────────────────────────

    @Test
    void aHeartbeatAfterAGapMarksTheSessionReconnected() {
        ProctoringSession session = session(ProctoringSession.SessionStatus.IN_PROGRESS);
        stubSession(session);
        // startExamSession mints the token and stamps the hash the heartbeat validates.
        var started = proctoringService.startExamSession(SESSION_ID, STUDENT_EMAIL);
        assertEquals("IN_PROGRESS", started.getStatus());

        // startExamSession stamps the TTL from configuration, which a unit test does not
        // have; the token itself is real, so only the clock needs extending.
        session.setSessionTokenExpiresAt(LocalDateTime.now().plusHours(1));
        // A gap of two missed client beats (10s each) means the client went away and
        // came back — before, this was silently swallowed and the monitor had no way to
        // show a temporary disconnection.
        session.setLastHeartbeatAt(LocalDateTime.now().minusSeconds(30));
        var payload = proctoringService.heartbeat(SESSION_ID, started.getSessionToken(),
                new HeartbeatRequest(System.currentTimeMillis(), "4g", "ACTIVE"), STUDENT_EMAIL);

        assertEquals(ProctoringSession.SessionStatus.RECONNECTED, session.getStatus());
        assertNotNull(session.getReconnectedAt());
        assertEquals("RECONNECTED", payload.get("status"));
        assertEquals("RECONNECTED", payload.get("lifecycleState"));
        assertEquals("CONNECTED", payload.get("connectionState"));
    }

    @Test
    void aFreshHeartbeatLeavesTheSessionInPlace() {
        ProctoringSession session = session(ProctoringSession.SessionStatus.IN_PROGRESS);
        stubSession(session);
        var started = proctoringService.startExamSession(SESSION_ID, STUDENT_EMAIL);
        session.setSessionTokenExpiresAt(LocalDateTime.now().plusHours(1));

        var payload = proctoringService.heartbeat(SESSION_ID, started.getSessionToken(),
                new HeartbeatRequest(System.currentTimeMillis(), "4g", "ACTIVE"), STUDENT_EMAIL);

        assertEquals(ProctoringSession.SessionStatus.IN_PROGRESS, session.getStatus());
        assertNull(session.getReconnectedAt());
        assertEquals("IN_PROGRESS", payload.get("lifecycleState"));
    }

    @Test
    void aLiveSessionThatGoesSilentReadsAsTemporarilyDisconnected() {
        ProctoringSession session = session(ProctoringSession.SessionStatus.IN_PROGRESS);
        stubSession(session);
        session.setLastHeartbeatAt(LocalDateTime.now().minusSeconds(30));

        var payload = proctoringService.getSessionStatus(SESSION_ID, STUDENT_EMAIL);

        assertEquals("TEMPORARILY_DISCONNECTED", payload.get("lifecycleState"));
        assertEquals("DISCONNECTED", payload.get("connectionState"));
    }
}
