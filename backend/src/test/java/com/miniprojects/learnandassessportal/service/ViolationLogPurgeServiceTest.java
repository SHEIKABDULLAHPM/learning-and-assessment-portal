package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.EvidenceCandidate;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The violation-log purge removes the LOG DATA on demand.
 *
 * <p>Pins the contract that matters for an irreversible admin action:</p>
 * <ul>
 *   <li>a dry run reports the population and changes <b>nothing</b>,</li>
 *   <li>an executed purge deletes the rows and audits the action,</li>
 *   <li>the durable per-session counters are kept unless explicitly reset,</li>
 *   <li>the counters are reset when asked for,</li>
 *   <li>live / held sessions are never touched.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ViolationLogPurgeServiceTest {

    @Mock private ProctoringViolationRepository violationRepository;
    @Mock private ProctoringSessionRepository sessionRepository;
    @Mock private AuditLogService auditLogService;

    private ViolationLogPurgeService service;

    @BeforeEach
    void setUp() {
        service = new ViolationLogPurgeService(
                violationRepository, sessionRepository, auditLogService);
    }

    private EvidenceCandidate candidate(long id, long sessionId) {
        return new EvidenceCandidate(id, sessionId, null,
                ProctoringSession.SessionStatus.TERMINATED, null, null, null);
    }

    @Test
    void aDryRunReportsThePopulationAndChangesNothing() {
        when(violationRepository.countAll(isNull())).thenReturn(36L);
        when(violationRepository.countProtectedFromPurge(any(), any(), any(), anyBoolean()))
                .thenReturn(2L);

        ViolationLogPurgeService.PurgeSummary summary =
                service.purge(null, false, false, true, "admin@example.com");

        assertEquals("DRY_RUN", summary.mode());
        assertEquals(36L, summary.totalRows());
        assertEquals(2L, summary.protectedRows());
        assertEquals(0, summary.deleted());
        assertTrue(summary.message().contains("nothing was changed"));

        // Nothing may be written on a dry run.
        verify(violationRepository, never()).deleteEvidenceByIds(any());
        verify(sessionRepository, never()).resetViolationCounters(any());
        verify(auditLogService, never()).logEvent(any(), any(), any(), any(), any(), any(), any(),
                any(), any(), any());
    }

    @Test
    void anExecutedPurgeDeletesTheRowsAndAuditsTheAction() {
        when(violationRepository.countAll(isNull())).thenReturn(3L);
        when(violationRepository.countProtectedFromPurge(any(), any(), any(), anyBoolean()))
                .thenReturn(0L);
        when(violationRepository.findPurgeCandidates(
                isNull(), any(), any(), anyBoolean(), any(Pageable.class)))
                .thenReturn(List.of(candidate(1L, 10L), candidate(2L, 10L), candidate(3L, 11L)));
        when(violationRepository.deleteEvidenceByIds(any())).thenReturn(3);

        ViolationLogPurgeService.PurgeSummary summary =
                service.purge(null, false, false, false, "admin@example.com");

        assertEquals("EXECUTED", summary.mode());
        assertEquals(3, summary.deleted());
        assertFalse(summary.partialWork());

        ArgumentCaptor<java.util.Collection<Long>> ids = ArgumentCaptor.forClass(java.util.Collection.class);
        verify(violationRepository).deleteEvidenceByIds(ids.capture());
        assertEquals(List.of(1L, 2L, 3L), List.copyOf(ids.getValue()));

        verify(auditLogService).logEvent(eq("admin@example.com"), eq("ADMIN"), eq("EVIDENCE"),
                any(), eq("VIOLATION_LOG_PURGE"), any(), any(), any(), any(), any());
    }

    @Test
    void theDurableCountersAreKeptByDefault() {
        when(violationRepository.countAll(isNull())).thenReturn(1L);
        when(violationRepository.countProtectedFromPurge(any(), any(), any(), anyBoolean()))
                .thenReturn(0L);
        when(violationRepository.findPurgeCandidates(
                isNull(), any(), any(), anyBoolean(), any(Pageable.class)))
                .thenReturn(List.of(candidate(1L, 10L)));
        when(violationRepository.deleteEvidenceByIds(any())).thenReturn(1);

        service.purge(null, false, false, false, "admin@example.com");

        // The report's historical totals must stay truthful by default.
        verify(sessionRepository, never()).resetViolationCounters(any());
    }

    @Test
    void theCountersAreResetWhenExplicitlyRequested() {
        when(violationRepository.countAll(isNull())).thenReturn(1L);
        when(violationRepository.countProtectedFromPurge(any(), any(), any(), anyBoolean()))
                .thenReturn(0L);
        when(violationRepository.findPurgeCandidates(
                isNull(), any(), any(), anyBoolean(), any(Pageable.class)))
                .thenReturn(List.of(candidate(1L, 10L)));
        when(violationRepository.deleteEvidenceByIds(any())).thenReturn(1);
        when(sessionRepository.resetViolationCounters(any())).thenReturn(1);

        ViolationLogPurgeService.PurgeSummary summary =
                service.purge(null, false, true, false, "admin@example.com");

        assertEquals(1, summary.countersReset());
        verify(sessionRepository).resetViolationCounters(any());
    }

    @Test
    void liveAndHeldSessionsAreNeverPurged() {
        when(violationRepository.countAll(isNull())).thenReturn(5L);
        when(violationRepository.countProtectedFromPurge(any(), any(), any(), anyBoolean()))
                .thenReturn(5L);
        // The candidate query is what enforces the guard in SQL; the Java side must
        // never widen it by asking for live rows unless told to.
        when(violationRepository.findPurgeCandidates(
                isNull(), any(), any(), eq(false), any(Pageable.class)))
                .thenReturn(List.of());

        ViolationLogPurgeService.PurgeSummary summary =
                service.purge(null, false, false, false, "admin@example.com");

        assertEquals(5L, summary.protectedRows());
        assertEquals(0, summary.deleted());
        assertTrue(summary.message().contains("protected"));

        verify(violationRepository).findPurgeCandidates(
                isNull(), any(), any(), eq(false), any(Pageable.class));
        verify(violationRepository, never()).findPurgeCandidates(
                isNull(), any(), any(), eq(true), any(Pageable.class));
    }

    @Test
    void aPurgeCanBeScopedToOneAssessment() {
        when(violationRepository.countAll(eq(6098L))).thenReturn(2L);
        when(violationRepository.countProtectedFromPurge(eq(6098L), any(), any(), anyBoolean()))
                .thenReturn(0L);
        when(violationRepository.findPurgeCandidates(
                eq(6098L), any(), any(), anyBoolean(), any(Pageable.class)))
                .thenReturn(List.of(candidate(1L, 10L)));
        when(violationRepository.deleteEvidenceByIds(any())).thenReturn(1);

        service.purge(6098L, false, false, false, "admin@example.com");

        verify(violationRepository).findPurgeCandidates(
                eq(6098L), any(), any(), anyBoolean(), any(Pageable.class));
    }
}
