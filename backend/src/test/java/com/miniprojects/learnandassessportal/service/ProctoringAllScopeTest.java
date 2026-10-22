package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.ProctoringViolation;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Regression cover for the system-wide ("all assessments") monitoring reads.
 *
 * <p>Bug: the controller used to pass the caller's email as the ownership scope for
 * every caller, so an ADMIN was scoped to "assessments owned by admin@example.com".
 * No assessment is owned by an admin, so both endpoints silently returned zero rows
 * and the admin audit view was empty. The fix is that a null scope means "no
 * instructor scope" (admin) and must hit the unscoped repository queries, while an
 * instructor email must still be restricted to that instructor's own assessments.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProctoringAllScopeTest {

    private static final String INSTRUCTOR = "owner@example.com";
    private static final String ADMIN = "admin@example.com";

    @Mock private ProctoringSessionRepository sessionRepository;
    @Mock private ProctoringViolationRepository violationRepository;
    @Mock private AuditLogService auditLogService;
    @Mock private AssessmentRepository assessmentRepository;

    @InjectMocks private ProctoringService proctoringService;

    // ── getAllAssessmentLogs ────────────────────────────────────────────────

    @Test
    void allLogsWithNullScopeReturnsSystemWideViolations() {
        when(violationRepository.findAllByOrderByDetectedAtDesc()).thenReturn(List.of());

        proctoringService.getAllAssessmentLogs(null, ADMIN);

        verify(violationRepository, times(1)).findAllByOrderByDetectedAtDesc();
        verify(violationRepository, never())
                .findBySession_Assessment_Instructor_EmailOrderByDetectedAtDesc(anyString());
    }

    @Test
    void allLogsForInstructorStaysScopedToOwnedAssessments() {
        when(violationRepository.findBySession_Assessment_Instructor_EmailOrderByDetectedAtDesc(INSTRUCTOR))
                .thenReturn(List.of());

        proctoringService.getAllAssessmentLogs(INSTRUCTOR, INSTRUCTOR);

        verify(violationRepository, times(1))
                .findBySession_Assessment_Instructor_EmailOrderByDetectedAtDesc(INSTRUCTOR);
        verify(violationRepository, never()).findAllByOrderByDetectedAtDesc();
    }

    /**
     * A system-wide read must still be attributed to the real admin in the audit
     * trail rather than degrading to "unknown", otherwise the audit record for a
     * cross-system evidence read loses its actor.
     */
    @Test
    void allLogsAuditTrailKeepsTheAdminActorOnASystemWideRead() {
        when(violationRepository.findAllByOrderByDetectedAtDesc()).thenReturn(List.of());

        proctoringService.getAllAssessmentLogs(null, ADMIN);

        verify(auditLogService, times(1)).logEvent(
                org.mockito.ArgumentMatchers.eq(ADMIN),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq("EVIDENCE"),
                org.mockito.ArgumentMatchers.eq("ALL"),
                org.mockito.ArgumentMatchers.eq("EVIDENCE_ALL_ASSESSMENT_LOG_ACCESS"),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.any());
    }

    // ── getAllAssessmentSummary ─────────────────────────────────────────────

    @Test
    void allSummaryWithNullScopeAggregatesEverySession() {
        when(sessionRepository.findAllByOrderByStartedAtDesc()).thenReturn(List.of());
        when(violationRepository.findAllByOrderByDetectedAtDesc()).thenReturn(List.of());

        Map<String, Object> payload = proctoringService.getAllAssessmentSummary(null, ADMIN);

        verify(sessionRepository, times(1)).findAllByOrderByStartedAtDesc();
        verify(sessionRepository, never())
                .findByAssessment_Instructor_EmailOrderByStartedAtDesc(anyString());
        verify(violationRepository, times(1)).findAllByOrderByDetectedAtDesc();
        assertEquals(0, payload.get("candidateCount"));
        // totalEvents is now the durable per-severity sum (Long, matching
        // ProctoringDetailsDto.totalEvents), not the raw logs.size().
        assertEquals(0L, payload.get("totalEvents"));
    }

    @Test
    void allSummaryForInstructorStaysScopedToOwnedAssessments() {
        when(sessionRepository.findByAssessment_Instructor_EmailOrderByStartedAtDesc(INSTRUCTOR))
                .thenReturn(List.of());
        when(violationRepository.findBySession_Assessment_Instructor_EmailOrderByDetectedAtDesc(INSTRUCTOR))
                .thenReturn(List.of());

        proctoringService.getAllAssessmentSummary(INSTRUCTOR, INSTRUCTOR);

        verify(sessionRepository, times(1))
                .findByAssessment_Instructor_EmailOrderByStartedAtDesc(INSTRUCTOR);
        verify(sessionRepository, never()).findAllByOrderByStartedAtDesc();
        verify(violationRepository, never()).findAllByOrderByDetectedAtDesc();
    }

    @Test
    void allSummaryAuditTrailKeepsTheAdminActorOnASystemWideRead() {
        when(sessionRepository.findAllByOrderByStartedAtDesc()).thenReturn(List.of());
        when(violationRepository.findAllByOrderByDetectedAtDesc()).thenReturn(List.of());

        proctoringService.getAllAssessmentSummary(null, ADMIN);

        verify(auditLogService, times(1)).logEvent(
                org.mockito.ArgumentMatchers.eq(ADMIN),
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

    // A system-wide read must not silently drop rows: the unscoped query result is
    // the one that gets mapped to DTOs.
    @Test
    void allLogsWithNullScopeUsesTheUnscopedQueryResult() {
        when(violationRepository.findAllByOrderByDetectedAtDesc()).thenReturn(List.of());
        when(violationRepository.findBySession_Assessment_Instructor_EmailOrderByDetectedAtDesc(ADMIN))
                .thenReturn(List.of(ProctoringViolation.builder().id(9L).build()));

        proctoringService.getAllAssessmentLogs(null, ADMIN);

        // The admin email is never used as an ownership scope, so nothing is returned
        // from that query and the result is driven purely by the system-wide rows.
        verify(violationRepository, never())
                .findBySession_Assessment_Instructor_EmailOrderByDetectedAtDesc(ADMIN);
    }

    private static String anyString() {
        return org.mockito.ArgumentMatchers.anyString();
    }
}
