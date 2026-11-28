package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.dto.ProctoringOverrideRequest;
import com.miniprojects.learnandassessportal.dto.ReportViolationRequest;
import com.miniprojects.learnandassessportal.dto.StartProctoringSessionRequest;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.model.ProctoringViolation;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotRepository;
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
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Workflow-level coverage of the proctoring session lifecycle as it exists TODAY.
 *
 * <p>This suite replaces the pre-redesign version (which asserted session approval
 * status, three-action overrides and slot cancellation on terminate — all
 * deliberately removed by the later redesigns). It pins the current contract:
 *
 * <ul>
 *   <li>the ASSESSMENT ATTENDANCE roll call is the only launch gate, so an
 *       un-marked student is refused at start with the same 403 the browser
 *       would have prevented,</li>
 *   <li>a rejoin-blocking termination still locks the student out of a new
 *       start until an instructor resume is granted,</li>
 *   <li>a happy start binds the attempt, moves the booking to CHECKED_IN and
 *       creates a session that is already APPROVED (setup complete — there is
 *       no approval queue),</li>
 *   <li>client violation reports still terminate at the policy limit,</li>
 *   <li>an instructor termination closes the session AND the attempt (so the
 *       student can no longer POST /finish), and then blocks a restart,</li>
 *   <li>the single override action is RESUME: reason required, inside the
 *       booking window, only for a blocked session, and it never creates a new
 *       attempt.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProctoringServiceWorkflowTest {

    @Mock
    private ProctoringSessionRepository sessionRepository;
    @Mock
    private ProctoringViolationRepository violationRepository;
    @Mock
    private StudentBookingRepository studentBookingRepository;
    @Mock
    private AssessmentRepository assessmentRepository;
    @Mock
    private UserRepository userRepository;
    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();
    @Mock
    private SimpMessagingTemplate messagingTemplate;
    @Mock
    private FrameCacheService frameCacheService;
    @Mock
    private AiProctoringGateway aiProctoringGateway;
    @Mock
    private AssessmentService assessmentService;
    @Mock
    private AuditLogService auditLogService;
    @Mock
    private AuthorizationPolicyService authorizationPolicyService;
    @Mock
    private ProctoringActionApprovalRepository actionApprovalRepository;
    @Mock
    private AiCapacityService aiCapacityService;
    @Mock
    private AssessmentAttemptRepository attemptRepository;
    @Mock
    private ExecutionSchedulerService executionSchedulerService;
    @Mock
    private AssessmentAttendanceService assessmentAttendanceService;
    @Mock
    private BookingSlotRepository bookingSlotRepository;

    @InjectMocks
    private ProctoringService proctoringService;

    @BeforeEach
    void setUp() {
        when(sessionRepository.save(any(ProctoringSession.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(violationRepository.save(any(ProctoringViolation.class))).thenAnswer(invocation -> {
            ProctoringViolation violation = invocation.getArgument(0);
            if (violation.getDetectedAt() == null) {
                violation.setDetectedAt(LocalDateTime.now());
            }
            return violation;
        });
        // Nothing blocking by default; individual tests override.
        when(sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(any()))
                .thenReturn(List.of());
        when(sessionRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdAndStatusInOrderByStartedAtDesc(any(), any(), any()))
                .thenReturn(List.of());
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(any(), any()))
                .thenReturn(Optional.empty());
        when(assessmentService.bindAttemptAtStart(any(), any(), any(), any()))
                .thenReturn(attempt(900L, AssessmentAttempt.AttemptStatus.IN_PROGRESS));
    }

    // ─── start: attendance is the launch gate ────────────────────────────────

    @Test
    void startSessionIsRefusedWhenAttendanceHasNotBeenMarkedPresent() {
        Assessment assessment = assessment(101L);
        User student = student(12, "attendance.student@example.com");
        StudentBooking booking = booking(assessment, student, now().minusMinutes(5), now().plusMinutes(55));

        when(assessmentRepository.findById(assessment.getAssessmentId())).thenReturn(Optional.of(assessment));
        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(studentBookingRepository.findActiveBooking(student.getUserId(), assessment.getAssessmentId()))
                .thenReturn(List.of(booking));
        doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Attendance pending. Your instructor has not marked you present for this slot yet."))
                .when(assessmentAttendanceService).assertPresentForLaunch(booking);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> proctoringService.startSession(startRequest(assessment), student.getEmail(), "127.0.0.1"));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        assertTrue(ex.getReason().contains("Attendance pending"));
        // Nothing was created and the booking was not advanced.
        verify(sessionRepository, never()).save(any(ProctoringSession.class));
        assertEquals(StudentBooking.BookingStatus.BOOKED, booking.getStatus());
    }

    @Test
    void startSessionIsRefusedWhenARejoinBlockingTerminationExists() {
        Assessment assessment = assessment(102L);
        User student = student(13, "blocked.student@example.com");
        StudentBooking booking = booking(assessment, student, now().minusMinutes(5), now().plusMinutes(55));

        ProctoringSession blocked = session("session-blocked", assessment, student,
                ProctoringSession.SessionStatus.TERMINATED);
        blocked.setRejectionReason("CLIENT_VIOLATION_REPORTED");

        when(assessmentRepository.findById(assessment.getAssessmentId())).thenReturn(Optional.of(assessment));
        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(studentBookingRepository.findActiveBooking(student.getUserId(), assessment.getAssessmentId()))
                .thenReturn(List.of(booking));
        when(sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(assessment.getAssessmentId()))
                .thenReturn(List.of(blocked));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> proctoringService.startSession(startRequest(assessment), student.getEmail(), "127.0.0.1"));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        assertTrue(ex.getReason().contains("A reattempt must be granted before you can start again"));
        verify(sessionRepository, never()).save(any(ProctoringSession.class));
    }

    @Test
    void startSessionBindsTheAttemptAndMarksTheBookingCheckedIn() {
        Assessment assessment = assessment(103L);
        User student = student(14, "happy.student@example.com");
        StudentBooking booking = booking(assessment, student, now().minusMinutes(5), now().plusMinutes(55));
        AssessmentAttempt attempt = attempt(901L, AssessmentAttempt.AttemptStatus.IN_PROGRESS);

        when(assessmentRepository.findById(assessment.getAssessmentId())).thenReturn(Optional.of(assessment));
        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(studentBookingRepository.findActiveBooking(student.getUserId(), assessment.getAssessmentId()))
                .thenReturn(List.of(booking));
        when(assessmentService.bindAttemptAtStart(eq(assessment.getAssessmentId()), eq(student.getUserId()),
                eq(booking.getSlot().getSlotId()), anyString())).thenReturn(attempt);

        var response = proctoringService.startSession(startRequest(assessment), student.getEmail(), "127.0.0.1");

        assertNotNull(response.getSessionId());
        assertEquals(student.getUserId(), response.getStudentId());
        // Setup-complete state: attendance already established launch eligibility.
        assertEquals("APPROVED", response.getStatus());
        // The booking is consumed as CHECKED_IN (still active, still holds the seat).
        assertEquals(StudentBooking.BookingStatus.CHECKED_IN, booking.getStatus());
        // The attempt is bound to the session rather than re-derived later.
        ArgumentCaptor<ProctoringSession> captor = ArgumentCaptor.forClass(ProctoringSession.class);
        verify(sessionRepository).save(captor.capture());
        assertEquals(attempt, captor.getValue().getAttempt());
        assertEquals(assessment, captor.getValue().getAssessment());
    }

    // ─── violation reporting ─────────────────────────────────────────────────

    @Test
    void reportViolationTerminatesTheSessionAtThePolicyLimit() {
        Assessment assessment = assessment(201L);
        User student = student(21, "violation.student@example.com");

        ProctoringSession inProgress = session("session-limit", assessment, student,
                ProctoringSession.SessionStatus.IN_PROGRESS);
        inProgress.setSessionTokenHash(hashToken("token-123"));
        // One short of the default maxViolationLimit (15) so this report crosses it.
        inProgress.setTotalViolations(14);

        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(sessionRepository.findBySessionId(inProgress.getSessionId())).thenReturn(Optional.of(inProgress));

        proctoringService.reportViolation(ReportViolationRequest.builder()
                .sessionId(inProgress.getSessionId())
                .violationType("MULTIPLE_FACES_DETECTED")
                .severity("HIGH")
                .details("Detected by client")
                .build(), "token-123", student.getEmail());

        assertEquals(ProctoringSession.SessionStatus.TERMINATED, inProgress.getStatus());
        assertEquals("POLICY_MAX_VIOLATIONS_REACHED", inProgress.getRejectionReason());
        assertNull(inProgress.getSessionTokenHash(), "a terminated session must not keep its exam token");
        verify(messagingTemplate, atLeastOnce())
                .convertAndSend(contains("/topic/proctoring/session/session-limit/status"), any(Map.class));
    }

    // ─── instructor termination ──────────────────────────────────────────────

    @Test
    void facultyTerminationClosesBothTheSessionAndTheAttemptAndThenBlocksARestart() {
        Assessment assessment = assessment(301L);
        User student = student(31, "terminate.student@example.com");
        User faculty = faculty(41, "terminate.faculty@example.com");

        ProctoringSession live = session("session-terminate", assessment, student,
                ProctoringSession.SessionStatus.IN_PROGRESS);
        live.setSessionTokenHash(hashToken("token-live"));
        AssessmentAttempt attempt = attempt(902L, AssessmentAttempt.AttemptStatus.IN_PROGRESS);

        StudentBooking booking = booking(assessment, student, now().minusMinutes(5), now().plusMinutes(55));

        when(userRepository.findByEmail(faculty.getEmail())).thenReturn(Optional.of(faculty));
        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(sessionRepository.findBySessionId(live.getSessionId())).thenReturn(Optional.of(live));
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                assessment.getAssessmentId(), student.getUserId())).thenReturn(Optional.of(attempt));
        when(assessmentRepository.findById(assessment.getAssessmentId())).thenReturn(Optional.of(assessment));
        when(studentBookingRepository.findActiveBooking(student.getUserId(), assessment.getAssessmentId()))
                .thenReturn(List.of(booking));

        var response = proctoringService.terminateSessionByFaculty(live.getSessionId(), faculty.getEmail());

        assertEquals("TERMINATED", response.getStatus());
        assertEquals(ProctoringSession.SessionStatus.TERMINATED, live.getStatus());
        assertNull(live.getSessionTokenHash());
        // The instructor action voids the exam: the attempt must be closed too,
        // otherwise the student could still POST /finish and be graded.
        assertEquals(AssessmentAttempt.AttemptStatus.TERMINATED, attempt.getStatus());
        verify(attemptRepository).save(attempt);
        verify(auditLogService).logEvent(eq(faculty.getEmail()), any(), eq("PROCTORING_SESSION"),
                eq(live.getSessionId()), eq("TERMINATE_SESSION"), any(Map.class), any(Map.class), any(), any(),
                anyString());

        // A later start for the same student is now refused (no reason recorded =
        // instructor termination, which locks by default).
        when(sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(assessment.getAssessmentId()))
                .thenReturn(List.of(live));
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> proctoringService.startSession(startRequest(assessment), student.getEmail(), "127.0.0.1"));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        assertTrue(ex.getReason().contains("A reattempt must be granted"));
    }

    // ─── the single override action: RESUME ──────────────────────────────────

    @Test
    void overrideRequiresAReason() {
        Assessment assessment = assessment(401L);
        User student = student(51, "reason.student@example.com");
        User faculty = faculty(61, "reason.faculty@example.com");

        ProctoringSession blocked = session("session-reason", assessment, student,
                ProctoringSession.SessionStatus.TERMINATED);
        blocked.setRejectionReason("CLIENT_VIOLATION_REPORTED");

        when(userRepository.findByEmail(faculty.getEmail())).thenReturn(Optional.of(faculty));
        when(sessionRepository.findBySessionId(blocked.getSessionId())).thenReturn(Optional.of(blocked));

        ProctoringOverrideRequest request = new ProctoringOverrideRequest();
        request.setReason("   ");

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> proctoringService.reviewBlockedSession(blocked.getSessionId(), request, faculty.getEmail()));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason().contains("reason is required"));
        assertEquals("CLIENT_VIOLATION_REPORTED", blocked.getRejectionReason(),
                "a refused override must not touch the session");
    }

    @Test
    void overrideResumesTheBlockedSessionInsideTheBookingWindow() {
        Assessment assessment = assessment(402L);
        User student = student(52, "resume.student@example.com");
        User faculty = faculty(62, "resume.faculty@example.com");

        ProctoringSession blocked = session("session-resume", assessment, student,
                ProctoringSession.SessionStatus.TERMINATED);
        blocked.setRejectionReason("CLIENT_VIOLATION_REPORTED");
        StudentBooking active = booking(assessment, student, now().minusMinutes(5), now().plusMinutes(55));

        when(userRepository.findByEmail(faculty.getEmail())).thenReturn(Optional.of(faculty));
        when(sessionRepository.findBySessionId(blocked.getSessionId())).thenReturn(Optional.of(blocked));
        when(sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(assessment.getAssessmentId()))
                .thenReturn(List.of(blocked));
        when(studentBookingRepository.findActiveBooking(student.getUserId(), assessment.getAssessmentId()))
                .thenReturn(List.of(active));

        ProctoringOverrideRequest request = new ProctoringOverrideRequest();
        request.setReason("Confirmed one-off network failure");

        Map<String, Object> result = proctoringService.reviewBlockedSession(blocked.getSessionId(), request,
                faculty.getEmail());

        assertEquals("RESUME", result.get("action"));
        assertEquals("INSTRUCTOR_REJOIN_ALLOWED", result.get("status"));
        assertEquals(Boolean.TRUE, result.get("rejoinAllowed"));
        assertEquals(Boolean.FALSE, result.get("blocked"));
        assertEquals(faculty.getEmail(), result.get("reviewedBy"));
        assertEquals("INSTRUCTOR_REJOIN_ALLOWED", blocked.getRejectionReason());
        // Same attempt: no new attempt or booking is created by a resume.
        verify(assessmentService, never()).bindAttemptAtStart(any(), any(), any(), any());
        verify(studentBookingRepository, never()).save(any(StudentBooking.class));

        // Forward evidence + the student-facing resume signal.
        ArgumentCaptor<ProctoringViolation> violationCaptor = ArgumentCaptor.forClass(ProctoringViolation.class);
        verify(violationRepository).save(violationCaptor.capture());
        assertEquals("INSTRUCTOR_RESUME", violationCaptor.getValue().getViolationType());

        ArgumentCaptor<Map> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(messagingTemplate, atLeastOnce()).convertAndSend(
                contains("/topic/proctoring/session/session-resume/status"), payloadCaptor.capture());
        assertTrue(payloadCaptor.getAllValues().stream().anyMatch(p -> "REJOIN_UNBLOCKED_BY_INSTRUCTOR".equals(p.get("event"))
                && "REJOIN_ALLOWED".equals(p.get("status"))
                && Boolean.TRUE.equals(p.get("rejoinAllowed"))
                && Boolean.FALSE.equals(p.get("blocked"))),
                "a resume must publish a non-terminal rejoin signal");
        assertFalse(payloadCaptor.getAllValues().stream().anyMatch(p -> "TERMINATED".equals(p.get("status"))));
    }

    @Test
    void overrideIsRefusedOnceTheBookingWindowHasClosed() {
        Assessment assessment = assessment(403L);
        User student = student(53, "window.student@example.com");
        User faculty = faculty(63, "window.faculty@example.com");

        ProctoringSession blocked = session("session-window", assessment, student,
                ProctoringSession.SessionStatus.TERMINATED);
        blocked.setRejectionReason("CLIENT_VIOLATION_REPORTED");

        when(userRepository.findByEmail(faculty.getEmail())).thenReturn(Optional.of(faculty));
        when(sessionRepository.findBySessionId(blocked.getSessionId())).thenReturn(Optional.of(blocked));
        when(studentBookingRepository.findActiveBooking(student.getUserId(), assessment.getAssessmentId()))
                .thenReturn(List.of());

        ProctoringOverrideRequest request = new ProctoringOverrideRequest();
        request.setReason("Late resume attempt");

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> proctoringService.reviewBlockedSession(blocked.getSessionId(), request, faculty.getEmail()));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason().contains("resume window for this booking has closed"));
        assertEquals("CLIENT_VIOLATION_REPORTED", blocked.getRejectionReason());
    }

    @Test
    void overrideIsRefusedForASessionThatIsNotBlocked() {
        Assessment assessment = assessment(404L);
        User student = student(54, "live.student@example.com");
        User faculty = faculty(64, "live.faculty@example.com");

        ProctoringSession inProgress = session("session-not-blocked", assessment, student,
                ProctoringSession.SessionStatus.IN_PROGRESS);

        when(userRepository.findByEmail(faculty.getEmail())).thenReturn(Optional.of(faculty));
        when(sessionRepository.findBySessionId(inProgress.getSessionId())).thenReturn(Optional.of(inProgress));

        ProctoringOverrideRequest request = new ProctoringOverrideRequest();
        request.setReason("Nothing to resume");

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> proctoringService.reviewBlockedSession(inProgress.getSessionId(), request, faculty.getEmail()));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason().contains("not overridable"));
        assertEquals(ProctoringSession.SessionStatus.IN_PROGRESS, inProgress.getStatus());
    }

    // ─── helpers ─────────────────────────────────────────────────────────────

    private static StartProctoringSessionRequest startRequest(Assessment assessment) {
        return StartProctoringSessionRequest.builder()
                .assessmentId(assessment.getAssessmentId())
                .webcamReady(true)
                .screenReady(true)
                .deviceHash("device-hash")
                .build();
    }

    private static LocalDateTime now() {
        return AssessmentSlotTimeUtil.nowDateTime();
    }

    private static Assessment assessment(Long id) {
        Assessment assessment = new Assessment();
        assessment.setAssessmentId(id);
        assessment.setTitle("Assessment " + id);
        assessment.setDurationMinutes(60);
        return assessment;
    }

    private static User student(Integer id, String email) {
        User user = new User();
        user.setUserId(id);
        user.setEmail(email);
        user.setFullName("Student " + id);
        user.setRole(User.Role.STUDENT);
        return user;
    }

    private static User faculty(Integer id, String email) {
        User user = new User();
        user.setUserId(id);
        user.setEmail(email);
        user.setFullName("Instructor " + id);
        user.setRole(User.Role.INSTRUCTOR);
        return user;
    }

    private static BookingSlot slot(LocalDateTime start, LocalDateTime end) {
        BookingSlot slot = new BookingSlot();
        slot.setSlotId(700L + Math.abs(start.getMinute()));
        slot.setStartDateTime(start);
        slot.setEndDateTime(end);
        slot.setDurationMinutes((int) java.time.Duration.between(start, end).toMinutes());
        slot.setMaxCapacity(30);
        slot.setBookedCount(1);
        return slot;
    }

    private static StudentBooking booking(Assessment assessment, User student, LocalDateTime start, LocalDateTime end) {
        StudentBooking booking = new StudentBooking();
        booking.setBookingId(800L + student.getUserId());
        booking.setAssessment(assessment);
        booking.setStudent(student);
        booking.setSlot(slot(start, end));
        booking.setStatus(StudentBooking.BookingStatus.BOOKED);
        return booking;
    }

    private static AssessmentAttempt attempt(Long id, AssessmentAttempt.AttemptStatus status) {
        AssessmentAttempt attempt = new AssessmentAttempt();
        attempt.setAttemptId(id);
        attempt.setStatus(status);
        return attempt;
    }

    private static ProctoringSession session(String sessionId, Assessment assessment, User student,
            ProctoringSession.SessionStatus status) {
        ProctoringSession session = new ProctoringSession();
        session.setSessionId(sessionId);
        session.setAssessment(assessment);
        session.setStudent(student);
        session.setStatus(status);
        session.setWebcamReady(true);
        session.setScreenReady(true);
        session.setTotalWarnings(0);
        session.setTotalViolations(0);
        session.setRiskScore(0.0);
        session.setStartedAt(LocalDateTime.now());
        return session;
    }

    private static String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
