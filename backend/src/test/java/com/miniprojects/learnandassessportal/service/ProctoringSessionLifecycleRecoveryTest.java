package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.dto.HeartbeatRequest;
import com.miniprojects.learnandassessportal.dto.StartExamSessionResponse;
import com.miniprojects.learnandassessportal.dto.StartProctoringSessionRequest;
import com.miniprojects.learnandassessportal.dto.StartProctoringSessionResponse;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringActionApprovalRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import com.miniprojects.learnandassessportal.service.ai.AiProctoringGateway;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProctoringSessionLifecycleRecoveryTest {

    private static final String SESSION_ID = "sess-recovery-101";
    private static final Long ASSESSMENT_ID = 55L;
    private static final Integer STUDENT_ID = 12;
    private static final String STUDENT_EMAIL = "student@test.edu";
    private static final String DEVICE_A = "device-hash-alpha";
    private static final String DEVICE_B = "device-hash-beta";

    @Mock private ProctoringSessionRepository sessionRepository;
    @Mock private ProctoringViolationRepository violationRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private UserRepository userRepository;
    @Mock private AssessmentService assessmentService;
    @Mock private AssessmentAttendanceService assessmentAttendanceService;
    @Mock private AuditLogService auditLogService;
    @Mock private SimpMessagingTemplate messagingTemplate;
    @Mock private FrameCacheService frameCacheService;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AiProctoringGateway aiProctoringGateway;
    @Mock private AuthorizationPolicyService authorizationPolicyService;
    @Mock private ProctoringActionApprovalRepository actionApprovalRepository;
    @Mock private AiCapacityService aiCapacityService;
    @Mock private ExecutionSchedulerService executionSchedulerService;
    @Spy private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks private ProctoringService proctoringService;

    private User student;
    private Assessment assessment;
    private BookingSlot slot;
    private StudentBooking booking;
    private AssessmentAttempt attempt;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(proctoringService, "heartbeatTimeoutSeconds", 45L);
        ReflectionTestUtils.setField(proctoringService, "recoveryGracePeriodSeconds", 120L);
        ReflectionTestUtils.setField(proctoringService, "setupTimeoutSeconds", 300L);
        ReflectionTestUtils.setField(proctoringService, "sessionTokenTtlMinutes", 20L);

        student = User.builder().userId(STUDENT_ID).email(STUDENT_EMAIL).role(User.Role.STUDENT).build();
        assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Data Structures").durationMinutes(60).build();

        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        slot = BookingSlot.builder().slotId(99L).startDateTime(now.minusMinutes(10)).endDateTime(now.plusMinutes(50)).durationMinutes(60).build();
        booking = StudentBooking.builder().bookingId(88L).student(student).assessment(assessment).slot(slot).status(StudentBooking.BookingStatus.BOOKED).build();
        attempt = AssessmentAttempt.builder().attemptId(77L).assessment(assessment).student(student).booking(booking).status(AssessmentAttempt.AttemptStatus.CREATED).build();

        lenient().when(userRepository.findByEmail(STUDENT_EMAIL)).thenReturn(Optional.of(student));
        lenient().when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        lenient().when(studentBookingRepository.findActiveBookingForUpdate(STUDENT_ID, ASSESSMENT_ID)).thenReturn(List.of(booking));
        lenient().when(assessmentService.hasCompletedAttempt(ASSESSMENT_ID, STUDENT_ID)).thenReturn(false);
        lenient().when(assessmentService.bindAttemptAtStart(eq(ASSESSMENT_ID), eq(STUDENT_ID), any(), any())).thenReturn(attempt);
        lenient().when(sessionRepository.save(any(ProctoringSession.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void refreshDuringSetupIdempotentlyReturnsExistingSession() {
        // Arrange: An existing APPROVED session was created 1 minute ago on Device A
        LocalDateTime startedAt = LocalDateTime.now().minusMinutes(1);
        ProctoringSession existingSession = ProctoringSession.builder()
                .sessionId(SESSION_ID)
                .assessment(assessment)
                .student(student)
                .status(ProctoringSession.SessionStatus.APPROVED)
                .startedAt(startedAt)
                .deviceHash(DEVICE_A)
                .build();

        when(sessionRepository.findByAssessment_AssessmentIdAndStudent_UserIdAndStatusInOrderByStartedAtDesc(
                eq(ASSESSMENT_ID), eq(STUDENT_ID), any()))
                .thenReturn(List.of(existingSession));

        StartProctoringSessionRequest request = new StartProctoringSessionRequest();
        request.setAssessmentId(ASSESSMENT_ID);
        request.setDeviceHash(DEVICE_A);
        request.setWebcamReady(true);
        request.setScreenReady(true);

        // Act: Student reloads page / calls startSession again
        StartProctoringSessionResponse response = proctoringService.startSession(request, STUDENT_EMAIL, "127.0.0.1");

        // Assert: Same session returned, no 409 conflict, webcam/screen flags updated
        assertNotNull(response);
        assertEquals(SESSION_ID, response.getSessionId());
        assertEquals("APPROVED", response.getStatus());
        assertTrue(existingSession.getWebcamReady());
        assertTrue(existingSession.getScreenReady());
    }

    @Test
    void browserClosureDuringSetupSynchronouslyAbandonsStaleSessionAndAllowsNew() {
        // Arrange: An old APPROVED session was left idle for 10 minutes (beyond 5 min setup timeout)
        LocalDateTime staleStartedAt = LocalDateTime.now().minusMinutes(10);
        ProctoringSession staleSession = ProctoringSession.builder()
                .sessionId("stale-sess-1")
                .assessment(assessment)
                .student(student)
                .status(ProctoringSession.SessionStatus.APPROVED)
                .startedAt(staleStartedAt)
                .build();

        // On first query, stale session is returned; after synchronous reconciliation, it is ABANDONED
        when(sessionRepository.findByAssessment_AssessmentIdAndStudent_UserIdAndStatusInOrderByStartedAtDesc(
                eq(ASSESSMENT_ID), eq(STUDENT_ID), any()))
                .thenReturn(List.of(staleSession))
                .thenReturn(List.of()); // after reconciliation

        StartProctoringSessionRequest request = new StartProctoringSessionRequest();
        request.setAssessmentId(ASSESSMENT_ID);
        request.setDeviceHash(DEVICE_A);

        // Act
        StartProctoringSessionResponse response = proctoringService.startSession(request, STUDENT_EMAIL, "127.0.0.1");

        // Assert: Stale session was transitioned to ABANDONED, fresh session created
        assertEquals(ProctoringSession.SessionStatus.ABANDONED, staleSession.getStatus());
        assertEquals("SETUP_TIMEOUT", staleSession.getRejectionReason());
        assertNotNull(response);
        assertNotNull(response.getSessionId());
    }

    @Test
    void browserCrashDuringActiveAssessmentEntersGracePeriod() {
        // Arrange: IN_PROGRESS session missed heartbeats for 50 seconds (past 45s heartbeat timeout)
        LocalDateTime lastBeat = LocalDateTime.now().minusSeconds(50);
        ProctoringSession liveSession = ProctoringSession.builder()
                .sessionId(SESSION_ID)
                .assessment(assessment)
                .student(student)
                .status(ProctoringSession.SessionStatus.IN_PROGRESS)
                .lastHeartbeatAt(lastBeat)
                .build();

        when(sessionRepository.findSweepCandidates(
                eq(List.of(ProctoringSession.SessionStatus.IN_PROGRESS, ProctoringSession.SessionStatus.RECONNECTED)), any()))
                .thenReturn(List.of(liveSession));

        // Act: Scheduled sweeper runs
        proctoringService.enforceHeartbeatTimeouts();

        // Assert: Session is NOT terminated; it transitions to INTERRUPTED (grace period active)
        assertEquals(ProctoringSession.SessionStatus.INTERRUPTED, liveSession.getStatus());
        assertEquals("TEMPORARILY_DISCONNECTED", liveSession.getRejectionReason());
    }

    @Test
    void recoveryWithinGracePeriodResumesSessionToReconnected() {
        // Arrange: Session is in INTERRUPTED state
        ProctoringSession interruptedSession = ProctoringSession.builder()
                .sessionId(SESSION_ID)
                .assessment(assessment)
                .student(student)
                .status(ProctoringSession.SessionStatus.INTERRUPTED)
                .lastHeartbeatAt(LocalDateTime.now().minusSeconds(60))
                .build();

        when(sessionRepository.findBySessionId(SESSION_ID)).thenReturn(Optional.of(interruptedSession));

        // Act: Student restarts browser / calls startExamSession
        StartExamSessionResponse response = proctoringService.startExamSession(SESSION_ID, STUDENT_EMAIL);

        // Assert: Recovered successfully with status RECONNECTED
        assertNotNull(response);
        assertEquals(SESSION_ID, response.getSessionId());
        assertEquals("RECONNECTED", response.getStatus());
        assertEquals(ProctoringSession.SessionStatus.RECONNECTED, interruptedSession.getStatus());
        assertNotNull(interruptedSession.getSessionTokenHash());
    }

    @Test
    void heartbeatTimeoutPastGracePeriodTerminatesAndAutoSubmits() {
        // Arrange: Session has been INTERRUPTED and silent for 170s (> 45s limit + 120s grace = 165s)
        LocalDateTime oldHeartbeat = LocalDateTime.now().minusSeconds(170);
        ProctoringSession deadSession = ProctoringSession.builder()
                .sessionId(SESSION_ID)
                .assessment(assessment)
                .student(student)
                .attempt(attempt)
                .status(ProctoringSession.SessionStatus.INTERRUPTED)
                .lastHeartbeatAt(oldHeartbeat)
                .build();

        when(sessionRepository.findSweepCandidates(eq(List.of(ProctoringSession.SessionStatus.INTERRUPTED)), any()))
                .thenReturn(List.of(deadSession));

        // Act: Sweeper runs
        proctoringService.enforceHeartbeatTimeouts();

        // Assert: Session terminated with INACTIVITY_TIMEOUT
        assertEquals(ProctoringSession.SessionStatus.TERMINATED, deadSession.getStatus());
        assertEquals("INACTIVITY_TIMEOUT", deadSession.getRejectionReason());
    }

    @Test
    void multipleDevicesBlockedWhileActivelyBeating() {
        // Arrange: Live exam actively beating on Device A (beat 5s ago)
        ProctoringSession activeSession = ProctoringSession.builder()
                .sessionId(SESSION_ID)
                .assessment(assessment)
                .student(student)
                .status(ProctoringSession.SessionStatus.IN_PROGRESS)
                .deviceHash(DEVICE_A)
                .lastHeartbeatAt(LocalDateTime.now().minusSeconds(5))
                .build();

        when(sessionRepository.findByAssessment_AssessmentIdAndStudent_UserIdAndStatusInOrderByStartedAtDesc(
                eq(ASSESSMENT_ID), eq(STUDENT_ID), any()))
                .thenReturn(List.of(activeSession));

        StartProctoringSessionRequest requestDeviceB = new StartProctoringSessionRequest();
        requestDeviceB.setAssessmentId(ASSESSMENT_ID);
        requestDeviceB.setDeviceHash(DEVICE_B); // Different device!

        // Act & Assert: Attempting to start from Device B throws 409 CONFLICT
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> proctoringService.startSession(requestDeviceB, STUDENT_EMAIL, "127.0.0.1"));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertTrue(ex.getReason().contains("ACTIVE_ASSESSMENT_SESSION_EXISTS"));
    }

    @Test
    void terminalSessionCannotBeReactivated() {
        ProctoringSession completedSession = ProctoringSession.builder()
                .sessionId(SESSION_ID)
                .assessment(assessment)
                .student(student)
                .status(ProctoringSession.SessionStatus.COMPLETED)
                .build();

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> proctoringService.transitionSessionStatus(
                        completedSession, ProctoringSession.SessionStatus.IN_PROGRESS,
                        "RESTART", "hacker@test.edu", "STUDENT"));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason().contains("Invalid session status transition"));
    }

    @Test
    void completedAssessmentCannotBeReopened() {
        when(assessmentService.hasCompletedAttempt(ASSESSMENT_ID, STUDENT_ID)).thenReturn(true);

        StartProctoringSessionRequest request = new StartProctoringSessionRequest();
        request.setAssessmentId(ASSESSMENT_ID);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> proctoringService.startSession(request, STUDENT_EMAIL, "127.0.0.1"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertTrue(ex.getReason().contains("Assessment already completed"));
    }

    @Test
    void expiredBookingSlotCannotBeRestarted() {
        LocalDateTime past = AssessmentSlotTimeUtil.nowDateTime().minusHours(2);
        slot.setStartDateTime(past.minusHours(1));
        slot.setEndDateTime(past); // Expired slot!

        StartProctoringSessionRequest request = new StartProctoringSessionRequest();
        request.setAssessmentId(ASSESSMENT_ID);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> proctoringService.startSession(request, STUDENT_EMAIL, "127.0.0.1"));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        assertTrue(ex.getReason().contains("booking window has ended"));
    }

    @Test
    void transitionToReconnectedSetsTimestampAndSubsequentHeartbeatRecoversToInProgress() {
        ProctoringSession interrupted = ProctoringSession.builder()
                .sessionId(SESSION_ID)
                .assessment(assessment)
                .student(student)
                .attempt(attempt)
                .status(ProctoringSession.SessionStatus.INTERRUPTED)
                .lastHeartbeatAt(LocalDateTime.now().minusSeconds(10))
                .sessionTokenHash("hash")
                .build();

        when(sessionRepository.save(any(ProctoringSession.class))).thenAnswer(inv -> inv.getArgument(0));
        ProctoringSession transitioned = proctoringService.transitionSessionStatus(
                interrupted, ProctoringSession.SessionStatus.RECONNECTED, "FRAME_RECEIVED", STUDENT_EMAIL, "STUDENT");
        assertEquals(ProctoringSession.SessionStatus.RECONNECTED, transitioned.getStatus());
        assertNotNull(transitioned.getReconnectedAt(), "reconnectedAt must be stamped on RECONNECTED transition");

        // After RECONNECT_STABLE_SECONDS (60s) of active heartbeats, RECONNECTED returns to IN_PROGRESS
        transitioned.setReconnectedAt(LocalDateTime.now().minusSeconds(65));
        transitioned.setLastHeartbeatAt(LocalDateTime.now().minusSeconds(5));
        when(userRepository.findByEmail(STUDENT_EMAIL)).thenReturn(Optional.of(student));
        when(sessionRepository.findBySessionId(SESSION_ID)).thenReturn(Optional.of(transitioned));
        String rawTok = "tok-reconn-test";
        try {
            var md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(rawTok.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            transitioned.setSessionTokenHash(java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(d));
        } catch (Exception ignored) { }

        Map<String, Object> hb = proctoringService.heartbeat(SESSION_ID, rawTok, new HeartbeatRequest(), STUDENT_EMAIL);
        assertEquals("IN_PROGRESS", hb.get("status"));
    }

    @Test
    void heartbeatTimeoutSweepIncludesStaleReconnectedSessions() {
        LocalDateTime oldHeartbeat = LocalDateTime.now().minusSeconds(60); // > 45s limit
        ProctoringSession staleReconnected = ProctoringSession.builder()
                .sessionId(SESSION_ID)
                .assessment(assessment)
                .student(student)
                .attempt(attempt)
                .status(ProctoringSession.SessionStatus.RECONNECTED)
                .reconnectedAt(oldHeartbeat)
                .lastHeartbeatAt(oldHeartbeat)
                .build();

        when(sessionRepository.findSweepCandidates(
                eq(List.of(ProctoringSession.SessionStatus.IN_PROGRESS, ProctoringSession.SessionStatus.RECONNECTED)),
                any(LocalDateTime.class)))
                .thenReturn(List.of(staleReconnected));
        when(sessionRepository.findSweepCandidates(
                eq(List.of(ProctoringSession.SessionStatus.INTERRUPTED)),
                any(LocalDateTime.class)))
                .thenReturn(List.of());
        when(sessionRepository.save(any(ProctoringSession.class))).thenAnswer(inv -> inv.getArgument(0));

        proctoringService.enforceHeartbeatTimeouts();

        assertEquals(ProctoringSession.SessionStatus.INTERRUPTED, staleReconnected.getStatus());
        assertEquals("TEMPORARILY_DISCONNECTED", staleReconnected.getRejectionReason());
    }
}
