package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import com.miniprojects.learnandassessportal.service.ai.AiProctoringGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Cover for the course/level filter on the cross-assessment monitoring reads.
 *
 * <p>The filter replaces the per-assessment selector on the Live Monitoring subsections,
 * so it must (a) intersect with — never replace — the caller's existing ownership scope,
 * and (b) run BEFORE any per-session work, so an out-of-scope session is not even looked
 * at (no booking query, no payload build, no dedupe vote).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProctoringScopeFilterTest {

    private static final String INSTRUCTOR = "owner@example.com";

    @Mock private ProctoringSessionRepository sessionRepository;
    @Mock private ProctoringViolationRepository violationRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.BookingSlotRepository bookingSlotRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.UserRepository userRepository;
    @Mock private com.fasterxml.jackson.databind.ObjectMapper objectMapper;
    @Mock private SimpMessagingTemplate messagingTemplate;
    @Mock private FrameCacheService frameCacheService;
    @Mock private AiProctoringGateway aiProctoringGateway;
    @Mock private AssessmentService assessmentService;
    @Mock private AuditLogService auditLogService;
    @Mock private AuthorizationPolicyService authorizationPolicyService;

    @InjectMocks private ProctoringService proctoringService;

    @BeforeEach
    void stubPolicyJsonReads() throws Exception {
        // resolveSessionPolicy() parses a snapshot; the stub yields a plain policy map so
        // payload building does not depend on a real ObjectMapper.
        when(objectMapper.readValue(anyString(), ArgumentMatchers.<TypeReference<Map<String, Object>>>any()))
                .thenReturn(Map.<String, Object>of("aiProctoring", Boolean.FALSE));
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");
    }

    // ── getMonitorSessions ──────────────────────────────────────────────────

    @Test
    void monitorKeepsOnlySessionsWhoseAssessmentTheScopeAllows() {
        when(sessionRepository
                .findByAssessment_Instructor_EmailAndStatusInOrderByStartedAtDesc(
                        eq(INSTRUCTOR), anyList()))
                .thenReturn(List.of(sessionOn(5L, "s-in", 7), sessionOn(6L, "s-out", 8)));
        when(assessmentService.resolveScopedAssessmentIds(INSTRUCTOR, 1, null))
                .thenReturn(Set.of(5L));

        List<Map<String, Object>> rows =
                proctoringService.getMonitorSessions(null, 1, null, INSTRUCTOR);

        assertEquals(1, rows.size());
        assertEquals(5L, rows.get(0).get("assessmentId"));
        verify(assessmentService, times(1)).resolveScopedAssessmentIds(INSTRUCTOR, 1, null);
    }

    /** No filter = the legacy read: no intersecting, no extra repository work. */
    @Test
    void monitorWithoutFiltersKeepsEveryOwnedSession() {
        when(sessionRepository
                .findByAssessment_Instructor_EmailAndStatusInOrderByStartedAtDesc(
                        eq(INSTRUCTOR), anyList()))
                .thenReturn(List.of(sessionOn(5L, "s-a", 7), sessionOn(6L, "s-b", 8)));

        List<Map<String, Object>> rows =
                proctoringService.getMonitorSessions(null, null, null, INSTRUCTOR);

        assertEquals(2, rows.size());
        verify(assessmentService, never()).resolveScopedAssessmentIds(anyString(), any(), any());
    }

    /** A single-assessment read is already ownership-asserted, so it is never re-filtered. */
    @Test
    void monitorForOneAssessmentIgnoresTheCourseAndLevelFilter() {
        when(sessionRepository
                .findByAssessment_AssessmentIdAndStatusInOrderByStartedAtDesc(anyLong(), anyList()))
                .thenReturn(List.of(sessionOn(6L, "s-only")));
        when(userRepository.findByEmail(INSTRUCTOR))
                .thenReturn(Optional.of(User.builder()
                        .userId(2).email(INSTRUCTOR).role(User.Role.INSTRUCTOR).build()));

        List<Map<String, Object>> rows =
                proctoringService.getMonitorSessions(6L, 1, 99L, INSTRUCTOR);

        assertEquals(1, rows.size());
        assertEquals(6L, rows.get(0).get("assessmentId"));
        verify(assessmentService, never()).resolveScopedAssessmentIds(anyString(), any(), any());
    }

    // ── helpers ─────────────────────────────────────────────────────────────

    private ProctoringSession sessionOn(Long assessmentId, String sessionId) {
        return sessionOn(assessmentId, sessionId, 7);
    }

    /**
     * The faculty monitor deduplicates to the latest session per STUDENT, so a
     * multi-row assertion needs distinct students.
     */
    private ProctoringSession sessionOn(Long assessmentId, String sessionId, int studentId) {
        ProctoringSession session = new ProctoringSession();
        session.setSessionId(sessionId);
        session.setAssessment(assessmentOn(assessmentId));
        session.setStudent(User.builder().userId(studentId).email("s" + studentId + "@x.in").fullName("Student").build());
        session.setStatus(ProctoringSession.SessionStatus.APPROVED);
        session.setStartedAt(LocalDateTime.now().minusMinutes(3));
        return session;
    }

    private Assessment assessmentOn(Long assessmentId) {
        Assessment assessment = new Assessment();
        assessment.setAssessmentId(assessmentId);
        assessment.setTitle("Assessment " + assessmentId);
        return assessment;
    }
}
