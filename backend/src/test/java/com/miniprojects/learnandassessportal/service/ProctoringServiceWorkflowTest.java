package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.dto.ProctoringOverrideRequest;
import com.miniprojects.learnandassessportal.dto.ReportViolationRequest;
import com.miniprojects.learnandassessportal.dto.StartProctoringSessionRequest;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentSlot;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.model.ProctoringViolation;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSlotRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringActionApprovalRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProctoringServiceWorkflowTest {

    @Mock
    private ProctoringSessionRepository sessionRepository;
    @Mock
    private ProctoringViolationRepository violationRepository;
    @Mock
    private AssessmentAttemptRepository attemptRepository;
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
    private AssessmentSlotRepository slotRepository;
    @Mock
    private AiProctoringGateway aiProctoringGateway;
    @Mock
    private AssessmentResultRepository assessmentResultRepository;
    @Mock
    private AssessmentSubmissionRepository assessmentSubmissionRepository;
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
    }

    @Test
    void startSessionShouldBlockRejoinForViolationTerminatedSession() {
        Assessment assessment = assessment(101L);
        User student = student(12, "student@example.com");

        ProctoringSession blocked = session("session-blocked", assessment, student, ProctoringSession.SessionStatus.TERMINATED);
        blocked.setRejectionReason("CLIENT_VIOLATION_REPORTED");

        AssessmentSlot todaySlot = new AssessmentSlot();
        todaySlot.setSlotDate(AssessmentSlotTimeUtil.today());
        // Slot window must be computed in the business timezone (Asia/Kolkata):
        // startSession validates the window against AssessmentSlotTimeUtil.now(),
        // so a UTC-derived LocalTime here makes the test flaky by the TZ offset.
        todaySlot.setSlotTime(AssessmentSlotTimeUtil.now().minusMinutes(10));
        todaySlot.setSlotIndex(1);
        todaySlot.setStatus(AssessmentSlot.SlotStatus.BOOKED);
        todaySlot.setAssessment(assessment);
        todaySlot.setStudent(student);

        when(assessmentRepository.findById(assessment.getAssessmentId())).thenReturn(Optional.of(assessment));
        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(slotRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdAndSlotDateAndStatusIn(
                any(), any(), any(), any()))
                .thenReturn(Optional.of(todaySlot));
        when(sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(assessment.getAssessmentId()))
                .thenReturn(List.of(blocked));

        StartProctoringSessionRequest request = StartProctoringSessionRequest.builder()
                .assessmentId(assessment.getAssessmentId())
                .build();

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
            () -> proctoringService.startSession(request, student.getEmail(), "127.0.0.1")
        );

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        assertTrue(ex.getReason().contains("session was ended by an instructor"));
    }

    @Test
    void reportViolationShouldTerminateSessionWhenThresholdCrossed() {
        Assessment assessment = assessment(201L);
        User student = student(21, "student2@example.com");

        ProctoringSession inProgress = session("session-1", assessment, student, ProctoringSession.SessionStatus.IN_PROGRESS);
        inProgress.setSessionTokenHash(hashToken("token-123"));
        // Start one violation short of the default maxViolationLimit (15) so the
        // report below crosses the policy threshold and triggers termination.
        inProgress.setTotalViolations(14);

        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(sessionRepository.findBySessionId(inProgress.getSessionId())).thenReturn(Optional.of(inProgress));

        ReportViolationRequest request = ReportViolationRequest.builder()
                .sessionId(inProgress.getSessionId())
                .violationType("MULTIPLE_FACES_DETECTED")
                .severity("HIGH")
                .details("Detected by client")
                .build();

        proctoringService.reportViolation(request, "token-123", student.getEmail());

        assertEquals(ProctoringSession.SessionStatus.TERMINATED, inProgress.getStatus());
        assertEquals("POLICY_MAX_VIOLATIONS_REACHED", inProgress.getRejectionReason());
        verify(messagingTemplate, atLeastOnce()).convertAndSend(contains("/topic/proctoring/session/session-1/status"), any(Map.class));
    }

    @Test
    void overrideApprovalFlowShouldAllowReattempt() {
        Assessment assessment = assessment(301L);
        User student = student(31, "student3@example.com");
        User faculty = faculty(41, "faculty@example.com");

        ProctoringSession source = session("session-source", assessment, student, ProctoringSession.SessionStatus.TERMINATED);
        source.setRejectionReason("CLIENT_VIOLATION_REPORTED");

        ProctoringSession olderBlocked = session("session-older", assessment, student, ProctoringSession.SessionStatus.TERMINATED);
        olderBlocked.setRejectionReason("TAB_SWITCH_LIMIT_REACHED");

        when(userRepository.findByEmail(faculty.getEmail())).thenReturn(Optional.of(faculty));
        when(sessionRepository.findBySessionId(source.getSessionId())).thenReturn(Optional.of(source));
        when(sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(assessment.getAssessmentId()))
                .thenReturn(List.of(source, olderBlocked));

        ProctoringOverrideRequest request = new ProctoringOverrideRequest();
        request.setAction("ALLOW_REATTEMPT");
        request.setReason("Reviewed and approved");

        Map<String, Object> result = proctoringService.reviewBlockedSession(source.getSessionId(), request, faculty.getEmail());

        assertFalse(Boolean.TRUE.equals(result.get("blocked")));
        assertEquals("REATTEMPT_ALLOWED", source.getRejectionReason());
        assertEquals("REATTEMPT_ALLOWED", olderBlocked.getRejectionReason());

        // The ALLOW_REATTEMPT override must push a resumable (non-terminal) signal to the
        // student's status topic so the client navigates them to the start flow instead of
        // treating the event as a terminal kick-out.
        ArgumentCaptor<Map> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(messagingTemplate, atLeastOnce()).convertAndSend(
                contains("/topic/proctoring/session/"), payloadCaptor.capture());
        java.util.List<Map> published = new java.util.ArrayList<>(payloadCaptor.getAllValues());
        boolean reattemptSignal = published.stream().anyMatch(p ->
                "REATTEMPT_ALLOWED".equals(p.get("status"))
                        && Boolean.TRUE.equals(p.get("rejoinAllowed"))
                        && Boolean.FALSE.equals(p.get("blocked")));
        assertTrue(reattemptSignal,
                "ALLOW_REATTEMPT override must publish status=REATTEMPT_ALLOWED + rejoinAllowed=true");
        verify(messagingTemplate, atLeastOnce()).convertAndSend(contains("/topic/proctoring/assessment/"), any(Map.class));
    }

    @Test
    void terminateSessionByFacultyShouldTerminateAndBlockReattempt() {
        Assessment assessment = assessment(305L);
        User student = student(32, "student-terminate@example.com");
        User faculty = faculty(42, "faculty-terminate@example.com");

        ProctoringSession session = session("session-terminate", assessment, student, ProctoringSession.SessionStatus.APPROVED);
        AssessmentSlot slot = new AssessmentSlot();
        slot.setAssessment(assessment);
        slot.setStudent(student);
        slot.setStatus(AssessmentSlot.SlotStatus.BOOKED);
        slot.setSlotDate(LocalDate.now());
        slot.setSlotTime(LocalTime.now());
        slot.setSlotIndex(1);

        when(userRepository.findByEmail(faculty.getEmail())).thenReturn(Optional.of(faculty));
        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(sessionRepository.findBySessionId(session.getSessionId())).thenReturn(Optional.of(session));
        when(sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(assessment.getAssessmentId()))
                .thenReturn(List.of(session));
        when(slotRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByBookedAtDesc(
                assessment.getAssessmentId(), student.getUserId())).thenReturn(Optional.of(slot));

        proctoringService.terminateSessionByFaculty(session.getSessionId(), faculty.getEmail());

        // Instructor termination marks the session TERMINATED without a recorded
        // reason; the rejoin-blocking logic treats a reason-less TERMINATED session
        // as blocking, so the student cannot start again until the instructor grants
        // a rejoin/reattempt. The slot itself is left untouched — Allow-Rejoin
        // resumes the same attempt, and slot cancellation stays an explicit
        // instructor action on the Student Allocations page.
        assertEquals(ProctoringSession.SessionStatus.TERMINATED, session.getStatus());
        assertEquals(null, session.getRejectionReason());
        assertEquals(AssessmentSlot.SlotStatus.BOOKED, slot.getStatus());
        assertTrue(proctoringService.isStudentBlockedForAssessment(assessment.getAssessmentId(), student.getEmail()));
    }

    @Test
    void rejoinUnblockShouldPublishRejoinAllowedSignal() {
        Assessment assessment = assessment(305L);
        User student = student(32, "student-rejoin@example.com");
        User faculty = faculty(42, "faculty-rejoin@example.com");

        ProctoringSession blocked = session("session-blocked-rejoin", assessment, student,
                ProctoringSession.SessionStatus.TERMINATED);
        blocked.setRejectionReason("CLIENT_VIOLATION_REPORTED");

        when(userRepository.findByEmail(faculty.getEmail())).thenReturn(Optional.of(faculty));
        when(sessionRepository.findBySessionId(blocked.getSessionId())).thenReturn(Optional.of(blocked));
        when(sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(assessment.getAssessmentId()))
                .thenReturn(List.of(blocked));

        proctoringService.allowRejoinByInstructor(blocked.getSessionId(), faculty.getEmail());

        assertEquals("INSTRUCTOR_REJOIN_ALLOWED", blocked.getRejectionReason());

        // The unblock signal must NOT carry the session's terminal TERMINATED status —
        // otherwise the student client force-exits instead of rejoining.
        ArgumentCaptor<Map> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(messagingTemplate, atLeastOnce()).convertAndSend(
                contains("/topic/proctoring/session/"), payloadCaptor.capture());
        java.util.List<Map> published = new java.util.ArrayList<>(payloadCaptor.getAllValues());
        boolean rejoinSignal = published.stream().anyMatch(p ->
                "REJOIN_UNBLOCKED_BY_INSTRUCTOR".equals(p.get("event"))
                        && "REJOIN_ALLOWED".equals(p.get("status"))
                        && Boolean.TRUE.equals(p.get("rejoinAllowed"))
                        && Boolean.FALSE.equals(p.get("blocked")));
        assertTrue(rejoinSignal,
                "Rejoin unblock must publish event=REJOIN_UNBLOCKED_BY_INSTRUCTOR status=REJOIN_ALLOWED rejoinAllowed=true");
        // Ensure no publish ever leaked a terminal TERMINATED status into the rejoin payload.
        assertFalse(published.stream().anyMatch(p ->
                "REJOIN_UNBLOCKED_BY_INSTRUCTOR".equals(p.get("event"))
                        && "TERMINATED".equals(p.get("status"))));
    }

    @Test
    void overrideRejectionFlowShouldKeepStudentBlocked() {
        Assessment assessment = assessment(401L);
        User student = student(51, "student4@example.com");
        User faculty = faculty(61, "faculty2@example.com");

        ProctoringSession source = session("session-keep-blocked", assessment, student, ProctoringSession.SessionStatus.TERMINATED);
        source.setRejectionReason("CLIENT_VIOLATION_REPORTED");

        when(userRepository.findByEmail(faculty.getEmail())).thenReturn(Optional.of(faculty));
        when(sessionRepository.findBySessionId(source.getSessionId())).thenReturn(Optional.of(source));

        ProctoringOverrideRequest request = new ProctoringOverrideRequest();
        request.setAction("KEEP_BLOCKED");
        request.setReason("Violation confirmed");

        Map<String, Object> result = proctoringService.reviewBlockedSession(source.getSessionId(), request, faculty.getEmail());

        assertTrue(Boolean.TRUE.equals(result.get("blocked")));
        assertTrue(String.valueOf(result.get("message")).contains("remains blocked"));
    }

    @Test
    void invalidStateTransitionsShouldBeRejected() {
        Assessment assessment = assessment(501L);
        User student = student(71, "student5@example.com");

        ProctoringSession terminated = session("session-ended", assessment, student, ProctoringSession.SessionStatus.TERMINATED);
        terminated.setSessionTokenHash(hashToken("token-terminated"));

        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(sessionRepository.findBySessionId(terminated.getSessionId())).thenReturn(Optional.of(terminated));

        ReportViolationRequest request = ReportViolationRequest.builder()
                .sessionId(terminated.getSessionId())
                .violationType("TAB_SWITCH_DETECTED")
                .severity("HIGH")
                .details("Late event")
                .build();

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> proctoringService.reportViolation(request, "token-terminated", student.getEmail())
        );

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason().contains("Session is not in progress"));
    }

    private static Assessment assessment(Long id) {
        Assessment assessment = new Assessment();
        assessment.setAssessmentId(id);
        assessment.setTitle("Assessment " + id);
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

    private static ProctoringSession session(String sessionId, Assessment assessment, User student, ProctoringSession.SessionStatus status) {
        ProctoringSession session = new ProctoringSession();
        session.setSessionId(sessionId);
        session.setAssessment(assessment);
        session.setStudent(student);
        session.setStatus(status);
        session.setApprovalStatus(ProctoringSession.ApprovalStatus.APPROVED);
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
