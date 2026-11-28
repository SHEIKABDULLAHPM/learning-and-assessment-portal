package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.ProctoringDetailsDto;
import com.miniprojects.learnandassessportal.dto.ProctoringSessionLogsResponse;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.model.ProctoringViolation;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotRepository;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The retention sweep may delete evidence, never the facts a report depends on.
 *
 * <p>These tests pin the durable contract: once {@code EvidenceRetentionService} has
 * stripped screenshots or deleted rows, the instructor report still shows the same event
 * totals, severity breakdown, fullscreen exits and termination reason, and it discloses
 * that the evidence is gone with the standard
 * {@link EvidenceRetentionService#EVIDENCE_NOTICE} copy.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProctoringEvidenceReportTest {

    private static final String INSTRUCTOR = "owner@example.com";
    private static final String SESSION_ID = "sess-1";
    private static final LocalDateTime STARTED = LocalDateTime.of(2026, 9, 1, 9, 0);
    private static final LocalDateTime ENDED = LocalDateTime.of(2026, 9, 1, 10, 0);

    @Mock private ProctoringSessionRepository sessionRepository;
    @Mock private ProctoringViolationRepository violationRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private BookingSlotRepository bookingSlotRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AuditLogService auditLogService;
    @Mock private UserRepository userRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;

    @InjectMocks private ProctoringService proctoringService;

    // ── session logs (instructor "violation logs" view) ───────────────────────

    @Test
    void logsReportTheDurableEventTotalOnceEvidenceWasStripped() {
        ProctoringSession session = session(2, 1, 3, 0);
        ProctoringViolation stripped = violation(session, "NO_FACE_DETECTED", "HIGH",
                LocalDateTime.of(2026, 9, 1, 9, 10));
        stripped.setEvidenceStrippedAt(LocalDateTime.of(2026, 9, 5, 3, 0));
        stripped.setScreenshotData(null);
        stripped.setDetails(null);
        when(userRepository.findByEmail(INSTRUCTOR)).thenReturn(Optional.of(instructor()));
        when(sessionRepository.findBySessionId(SESSION_ID)).thenReturn(Optional.of(session));
        when(violationRepository.findBySession_SessionIdOrderByDetectedAtDesc(SESSION_ID))
                .thenReturn(List.of(stripped));

        ProctoringSessionLogsResponse logs = proctoringService.getSessionLogs(SESSION_ID, INSTRUCTOR);

        assertEquals(6L, logs.getTotalEvents());          // 2 LOW + 1 MEDIUM + 3 HIGH
        assertEquals(4, logs.getTotalViolations());       // session counters untouched
        assertEquals(2, logs.getTotalWarnings());
        assertEquals(EvidenceRetentionService.EVIDENCE_NOTICE, logs.getEvidenceNotice());
        assertEquals(1, logs.getLogs().size());
        assertNotNull(logs.getLogs().get(0).getEvidenceStrippedAt());
        assertNull(logs.getLogs().get(0).getScreenshotData());
        verify(auditLogService).logEvent(
                org.mockito.ArgumentMatchers.eq(INSTRUCTOR),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq("EVIDENCE"),
                org.mockito.ArgumentMatchers.eq(SESSION_ID),
                org.mockito.ArgumentMatchers.eq("EVIDENCE_SESSION_LOG_ACCESS"),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void logsCarryNoNoticeWhileEvidenceIsIntact() {
        ProctoringSession session = session(0, 0, 1, 0);
        ProctoringViolation intact = violation(session, "MULTIPLE_FACE_DETECTED", "HIGH",
                LocalDateTime.of(2026, 9, 1, 9, 20));
        intact.setScreenshotData("{\"webcam\":\"abc\"}");
        intact.setDetails("second person visible");
        when(userRepository.findByEmail(INSTRUCTOR)).thenReturn(Optional.of(instructor()));
        when(sessionRepository.findBySessionId(SESSION_ID)).thenReturn(Optional.of(session));
        when(violationRepository.findBySession_SessionIdOrderByDetectedAtDesc(SESSION_ID))
                .thenReturn(List.of(intact));

        ProctoringSessionLogsResponse logs = proctoringService.getSessionLogs(SESSION_ID, INSTRUCTOR);

        assertNull(logs.getEvidenceNotice());
        assertEquals(1, logs.getTotalEvents());
        assertEquals("{\"webcam\":\"abc\"}", logs.getLogs().get(0).getScreenshotData());
    }

    // ── proctoring details (report / student-facing provenance) ───────────────

    @Test
    void aPurgedSessionStillReportsCountsSeverityAndTermination() {
        ProctoringSession session = session(8, 3, 1, 0);
        session.setEvidencePurgedAt(LocalDateTime.of(2026, 10, 5, 3, 0));
        session.setThresholdReached(true);
        session.setTerminationReasonFinal("POLICY_MAX_VIOLATIONS_REACHED");
        session.setTerminatedAt(LocalDateTime.of(2026, 9, 1, 9, 40));
        session.setFullscreenExitCount(5);
        when(sessionRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByStartedAtDesc(1L, 7))
                .thenReturn(Optional.of(session));
        when(violationRepository.findBySession_SessionIdOrderByDetectedAtDesc(SESSION_ID))
                .thenReturn(List.of());   // every row was deleted by the sweep

        ProctoringDetailsDto details = proctoringService.getStudentProctoringDetails(1L, 7);

        assertNotNull(details);
        assertEquals(12L, details.getTotalEvents());
        assertEquals(Integer.valueOf(8), details.getViolationsBySeverity().get("LOW"));
        assertEquals(Integer.valueOf(3), details.getViolationsBySeverity().get("MEDIUM"));
        assertEquals(Integer.valueOf(1), details.getViolationsBySeverity().get("HIGH"));
        assertEquals(Integer.valueOf(0), details.getViolationsBySeverity().get("CRITICAL"));
        assertEquals(5, details.getFullscreenExitCount());
        assertEquals(Boolean.TRUE, details.getThresholdReached());
        assertEquals("POLICY_MAX_VIOLATIONS_REACHED", details.getTerminationReason());
        assertEquals(LocalDateTime.of(2026, 9, 1, 9, 40), details.getTerminatedAt());
        assertEquals(session.getEvidencePurgedAt(), details.getEvidencePurgedAt());
        assertEquals(Boolean.FALSE, details.getEvidenceAvailable());
        assertEquals(EvidenceRetentionService.EVIDENCE_NOTICE, details.getEvidenceNotice());
        assertTrue(details.getEvents().isEmpty());
    }

    @Test
    void fullscreenExitsFallBackToTheRowsWhenTheColumnWasNeverWritten() {
        ProctoringSession session = session(1, 0, 0, 0);
        session.setFullscreenExitCount(null);   // session recorded before V075
        ProctoringViolation exit = violation(session, "FULLSCREEN_EXIT_DETECTED", "LOW",
                LocalDateTime.of(2026, 9, 1, 9, 30));
        when(sessionRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByStartedAtDesc(1L, 7))
                .thenReturn(Optional.of(session));
        when(violationRepository.findBySession_SessionIdOrderByDetectedAtDesc(SESSION_ID))
                .thenReturn(List.of(exit));

        ProctoringDetailsDto details = proctoringService.getStudentProctoringDetails(1L, 7);

        assertEquals(1, details.getFullscreenExitCount());
        assertEquals(1L, details.getTotalEvents());
        assertNull(details.getEvidenceNotice());
    }

    // ── monitoring summary ────────────────────────────────────────────────────

    /** The summary must not collapse to 0 just because the rows were purged. */
    @Test
    void summaryTotalEventsComesFromTheDurableCountersNotTheRowList() {
        ProctoringSession session = session(4, 2, 3, 1);
        when(sessionRepository.findAllByOrderByStartedAtDesc()).thenReturn(List.of(session));
        when(violationRepository.findAllByOrderByDetectedAtDesc()).thenReturn(List.of());

        Map<String, Object> payload = proctoringService.getAllAssessmentSummary(null, "admin@example.com");

        assertEquals(1, payload.get("candidateCount"));
        assertEquals(10L, payload.get("totalEvents"));     // not 0 - the rows are gone
        verify(auditLogService).logEvent(
                org.mockito.ArgumentMatchers.eq("admin@example.com"),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq("EVIDENCE"),
                org.mockito.ArgumentMatchers.eq("ALL"),
                org.mockito.ArgumentMatchers.eq("EVIDENCE_ALL_SUMMARY_ACCESS"),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.any());
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private static User instructor() {
        return User.builder().userId(2).email(INSTRUCTOR).fullName("Owner")
                .role(User.Role.INSTRUCTOR).build();
    }

    private static ProctoringSession session(int low, int medium, int high, int critical) {
        User student = User.builder().userId(7).fullName("Student One")
                .email("student@example.com").role(User.Role.STUDENT).build();
        Assessment assessment = Assessment.builder().assessmentId(1L).title("Paper").build();
        return ProctoringSession.builder()
                .sessionId(SESSION_ID)
                .status(ProctoringSession.SessionStatus.COMPLETED)
                .student(student)
                .assessment(assessment)
                .startedAt(STARTED)
                .endedAt(ENDED)
                // What the enforcement path maintains: violations exclude warnings.
                .totalViolations(medium + high + critical)
                .totalWarnings(low)
                .violationLowCount(low)
                .violationMediumCount(medium)
                .violationHighCount(high)
                .violationCriticalCount(critical)
                .build();
    }

    private static ProctoringViolation violation(ProctoringSession session, String type, String severity,
            LocalDateTime detectedAt) {
        return ProctoringViolation.builder()
                .session(session)
                .violationType(type)
                .severity(severity)
                .detectedAt(detectedAt)
                .confidence(0.9)
                .build();
    }
}
