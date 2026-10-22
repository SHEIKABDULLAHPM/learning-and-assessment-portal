package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.EvidenceCandidate;
import com.miniprojects.learnandassessportal.dto.EvidenceCleanupRunSummary;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.model.SystemSetting;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
import com.miniprojects.learnandassessportal.repository.SystemSettingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Pins the production rules of the proctoring evidence-retention sweep:
 *
 * <ul>
 *   <li>bounded batches - a phase can never spend more than
 *       {@code EvidenceRetentionService.MAX_BATCHES_PER_PHASE} statements;</li>
 *   <li>dry-run reports exact counts and writes nothing;</li>
 *   <li>compliance holds and live sessions are never touched (checked both in SQL and
 *       in Java immediately before the write);</li>
 *   <li>the lock stops a concurrent run instead of double-processing a batch;</li>
 *   <li>equal retention (90/90, the day-one default) deletes without stripping, so the
 *       behaviour is identical to the pre-V075 purge;</li>
 *   <li>a completed run is idempotent - a re-run finds no candidates and writes no audit
 *       event;</li>
 *   <li>honest reporting - an {@code EXECUTED} run states what it actually changed (or
 *       that nothing was eligible), flags {@code partialWork} when the batch cap stopped a
 *       phase early, and a FAILED run is audited as well as logged;</li>
 *   <li>{@code system_settings} is authoritative; the env property is only a seed.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EvidenceRetentionServiceTest {

    private static final LocalDateTime HOLD_FUTURE = LocalDateTime.of(2100, 1, 1, 0, 0);
    private static final LocalDateTime HOLD_PAST = LocalDateTime.of(2000, 1, 1, 0, 0);

    @Mock private SystemSettingRepository systemSettingRepository;
    @Mock private ProctoringViolationRepository violationRepository;
    @Mock private ProctoringSessionRepository sessionRepository;
    @Mock private EvidenceCleanupLock cleanupLock;
    @Mock private AuditLogService auditLogService;

    @InjectMocks private EvidenceRetentionService service;

    @BeforeEach
    void seedLockAsAlwaysFreeAndEnvFallbacks() {
        when(cleanupLock.tryRunLocked(any())).thenAnswer(invocation -> {
            invocation.getArgument(0, Runnable.class).run();
            return true;
        });
        ReflectionTestUtils.setField(service, "fallbackEvidenceRetentionDays", 90L);
        ReflectionTestUtils.setField(service, "fallbackLogRetentionDays", 90L);
    }

    // ── policy resolution ─────────────────────────────────────────────────────

    @Test
    void settingsRowIsAuthoritativeOverTheEnvProperty() {
        givenSettings(true, false, 14, 30, 250);
        ReflectionTestUtils.setField(service, "fallbackEvidenceRetentionDays", 7L);
        ReflectionTestUtils.setField(service, "fallbackLogRetentionDays", 7L);

        EvidenceRetentionService.RetentionPolicy policy = service.resolvePolicy();

        assertTrue(policy.enabled());
        assertFalse(policy.dryRun());
        assertEquals(14, policy.evidenceDays());
        assertEquals(30, policy.logDays());
        assertEquals(250, policy.batch());
    }

    @Test
    void aMissingSettingsRowFallsBackToTheEnvSeed() {
        when(systemSettingRepository.findById(1)).thenReturn(Optional.empty());
        ReflectionTestUtils.setField(service, "fallbackEvidenceRetentionDays", 11L);
        ReflectionTestUtils.setField(service, "fallbackLogRetentionDays", 12L);

        EvidenceRetentionService.RetentionPolicy policy = service.resolvePolicy();

        assertTrue(policy.enabled());
        assertEquals(11, policy.evidenceDays());
        assertEquals(12, policy.logDays());
        assertEquals(500, policy.batch());
    }

    @Test
    void batchIsClampedToAUsefulRange() {
        givenSettings(true, false, 90, 90, 0);
        assertEquals(1, service.resolvePolicy().batch());

        givenSettings(true, false, 90, 90, 900_000);
        assertEquals(5000, service.resolvePolicy().batch());
    }

    @Test
    void aDisabledFlagIsRespectedEvenWhenEverythingElseIsConfigured() {
        givenSettings(false, false, 90, 90, 500);
        EvidenceCleanupRunSummary summary = service.runCleanup(null);

        assertEquals(EvidenceRetentionService.MODE_SKIPPED_DISABLED, summary.getMode());
        verifyNoInteractions(violationRepository, cleanupLock, auditLogService);
    }

    // ── dry run ───────────────────────────────────────────────────────────────

    @Test
    void dryRunReportsExactCountsAndWritesNothing() {
        givenSettings(true, false, 90, 90, 500);
        when(violationRepository.countByDetectedAtBefore(any())).thenReturn(7L);
        when(violationRepository.countStripCandidatesBetween(any(), any()))
                .thenReturn(0L);
        when(violationRepository.countProtectedByHoldOrLiveSession(any(), any(), any())).thenReturn(2L);

        EvidenceCleanupRunSummary summary = service.runCleanup(Boolean.TRUE);

        assertEquals(EvidenceRetentionService.MODE_DRY_RUN, summary.getMode());
        assertEquals(7L, summary.getDeleteCandidates());
        assertEquals(0L, summary.getStripCandidates());
        assertEquals(2L, summary.getProtectedByHoldOrLiveSession());
        assertEquals(0L, summary.getDeleted());
        assertEquals(0L, summary.getStripped());
        verify(cleanupLock, never()).tryRunLocked(any());
        verify(violationRepository, never()).deleteEvidenceByIds(anyCollection());
        verify(violationRepository, never()).stripEvidenceByIds(anyCollection(), any());
        verify(sessionRepository, never()).markEvidencePurged(anyList(), any());
        verifyNoInteractions(auditLogService);
        assertNotNull(service.getLastRun());
        assertEquals(summary, service.getLastRun());
    }

    /** The admin override wins both ways - the stored flag is only the default. */
    @Test
    void overrideForcesEitherModeRegardlessOfTheStoredFlag() {
        givenSettings(true, true, 90, 90, 500);
        when(violationRepository.countByDetectedAtBefore(any())).thenReturn(0L);
        when(violationRepository.countStripCandidatesBetween(any(), any()))
                .thenReturn(0L);
        when(violationRepository.countProtectedByHoldOrLiveSession(any(), any(), any())).thenReturn(0L);

        EvidenceCleanupRunSummary executed = service.runCleanup(Boolean.FALSE);
        assertEquals(EvidenceRetentionService.MODE_EXECUTED, executed.getMode());
        assertEquals(Boolean.FALSE, executed.getDryRun());

        EvidenceCleanupRunSummary dry = service.runCleanup(Boolean.TRUE);
        assertEquals(EvidenceRetentionService.MODE_DRY_RUN, dry.getMode());
        assertEquals(Boolean.TRUE, dry.getDryRun());
    }

    // ── retention windows ─────────────────────────────────────────────────────

    /** 90/90 is the day-one default: identical cutoffs mean the strip window is empty. */
    @Test
    void equalRetentionDeletesWithoutStripping() {
        givenSettings(true, false, 90, 90, 500);
        EvidenceCleanupRunSummary planned = service.runCleanup(Boolean.TRUE);

        assertEquals(planned.getLogCutoff(), planned.getEvidenceCutoff());
        assertEquals(0L, planned.getStripCandidates());
        verify(violationRepository).countStripCandidatesBetween(
                planned.getLogCutoff(), planned.getEvidenceCutoff());

        when(violationRepository.countByDetectedAtBefore(any())).thenReturn(1L);
        when(violationRepository.countProtectedByHoldOrLiveSession(any(), any(), any())).thenReturn(0L);
        when(violationRepository.findEvidenceCandidates(any(), any(), any(), any(PageRequest.class)))
                .thenReturn(List.of(candidate(1L, 1L, null, ProctoringSession.SessionStatus.TERMINATED)))
                .thenReturn(List.of());
        when(violationRepository.deleteEvidenceByIds(anyCollection())).thenReturn(1);
        when(sessionRepository.markEvidencePurged(anyList(), any())).thenReturn(1);
        // With the window empty the strip phase finds nothing to do.
        when(violationRepository.findStripCandidates(any(), any(), any(), any(PageRequest.class)))
                .thenReturn(List.of());

        EvidenceCleanupRunSummary executed = service.runCleanup(Boolean.FALSE);

        assertEquals(EvidenceRetentionService.MODE_EXECUTED, executed.getMode());
        assertEquals(1L, executed.getDeleted());
        assertEquals(0L, executed.getStripped());
        verify(violationRepository, never()).stripEvidenceByIds(anyCollection(), any());
    }

    /** evidence < log: rows inside the log window keep the event, lose the payload. */
    @Test
    void shorterEvidenceRetentionStripsInsteadOfDeleting() {
        givenSettings(true, false, 10, 90, 500);
        EvidenceCleanupRunSummary planned = service.runCleanup(Boolean.TRUE);
        assertTrue(planned.getLogCutoff().isBefore(planned.getEvidenceCutoff()));

        when(violationRepository.countByDetectedAtBefore(any())).thenReturn(0L);
        when(violationRepository.countStripCandidatesBetween(any(), any()))
                .thenReturn(5L);
        when(violationRepository.countProtectedByHoldOrLiveSession(any(), any(), any())).thenReturn(0L);
        when(violationRepository.findEvidenceCandidates(any(), any(), any(), any(PageRequest.class)))
                .thenReturn(List.of());
        when(violationRepository.findStripCandidates(any(), any(), any(), any(PageRequest.class)))
                .thenReturn(List.of(
                        candidate(11L, 1L, null, ProctoringSession.SessionStatus.COMPLETED),
                        candidate(12L, 1L, null, ProctoringSession.SessionStatus.COMPLETED),
                        candidate(13L, 1L, null, ProctoringSession.SessionStatus.COMPLETED)))
                .thenReturn(List.of());
        when(violationRepository.stripEvidenceByIds(anyCollection(), any())).thenReturn(3);

        EvidenceCleanupRunSummary executed = service.runCleanup(Boolean.FALSE);

        assertEquals(EvidenceRetentionService.MODE_EXECUTED, executed.getMode());
        assertEquals(5L, executed.getStripCandidates());
        assertEquals(0L, executed.getDeleted());
        assertEquals(3L, executed.getStripped());
        verify(violationRepository, never()).deleteEvidenceByIds(anyCollection());
        verify(violationRepository).stripEvidenceByIds(
                eq(List.of(11L, 12L, 13L)), any(LocalDateTime.class));
        verify(sessionRepository, never()).markEvidencePurged(anyList(), any());
    }

    /** logRetention 0 is the documented opt-out: the delete phase never runs. */
    @Test
    void zeroLogRetentionDisablesTheDeletePhase() {
        givenSettings(true, false, 90, 0, 500);
        EvidenceCleanupRunSummary planned = service.runCleanup(Boolean.TRUE);

        assertNull(planned.getLogCutoff());
        assertNotNull(planned.getEvidenceCutoff());
        assertEquals(0L, planned.getDeleteCandidates());
        verify(violationRepository, never()).countByDetectedAtBefore(any());
    }

    // ── bounded batches ───────────────────────────────────────────────────────

    @Test
    void aShortBatchEndsThePhaseInsteadOfLooping() {
        givenSettings(true, false, 90, 90, 2);
        AtomicInteger query = new AtomicInteger();
        when(violationRepository.countByDetectedAtBefore(any())).thenReturn(3L);
        when(violationRepository.countProtectedByHoldOrLiveSession(any(), any(), any())).thenReturn(0L);
        when(violationRepository.findEvidenceCandidates(any(), any(), any(), any(PageRequest.class)))
                .thenAnswer(invocation -> {
                    int call = query.getAndIncrement();
                    if (call == 0) {
                        return List.of(candidate(1L, 1L, null, ProctoringSession.SessionStatus.TERMINATED),
                                candidate(2L, 1L, null, ProctoringSession.SessionStatus.TERMINATED));
                    }
                    if (call == 1) {
                        return List.of(candidate(3L, 2L, null, ProctoringSession.SessionStatus.COMPLETED));
                    }
                    throw new IllegalStateException("phase must stop once a batch comes back short");
                });
        when(violationRepository.deleteEvidenceByIds(anyCollection())).thenReturn(2, 1);
        when(sessionRepository.markEvidencePurged(anyList(), any())).thenReturn(1, 1);
        when(violationRepository.findStripCandidates(any(), any(), any(), any(PageRequest.class)))
                .thenReturn(List.of());

        EvidenceCleanupRunSummary summary = service.runCleanup(Boolean.FALSE);

        assertEquals(EvidenceRetentionService.MODE_EXECUTED, summary.getMode());
        assertEquals(3L, summary.getDeleted());
        assertEquals(2, summary.getBatch());
        assertEquals(Boolean.FALSE, summary.getPartialWork());
        verify(violationRepository).deleteEvidenceByIds(List.of(1L, 2L));
        verify(violationRepository).deleteEvidenceByIds(List.of(3L));
        verify(violationRepository, times(2)).findEvidenceCandidates(any(), any(), any(), any(PageRequest.class));
    }

    @Test
    void onePhaseNeverSpendsMoreThanTheBatchCap() {
        givenSettings(true, false, 90, 90, 10);
        when(violationRepository.countByDetectedAtBefore(any())).thenReturn(10_000L);
        when(violationRepository.countProtectedByHoldOrLiveSession(any(), any(), any())).thenReturn(0L);
        List<EvidenceCandidate> full = new ArrayList<>();
        for (long id = 1; id <= 10; id++) {
            full.add(candidate(id, id, null, ProctoringSession.SessionStatus.TERMINATED));
        }
        when(violationRepository.findEvidenceCandidates(any(), any(), any(), any(PageRequest.class)))
                .thenReturn(full);
        when(violationRepository.deleteEvidenceByIds(anyCollection())).thenReturn(10);
        when(sessionRepository.markEvidencePurged(anyList(), any())).thenReturn(1);
        when(violationRepository.findStripCandidates(any(), any(), any(), any(PageRequest.class)))
                .thenReturn(List.of());

        EvidenceCleanupRunSummary summary = service.runCleanup(Boolean.FALSE);

        int cap = EvidenceRetentionService.MAX_BATCHES_PER_PHASE;
        verify(violationRepository, times(cap)).findEvidenceCandidates(any(), any(), any(), any(PageRequest.class));
        verify(violationRepository, times(cap)).deleteEvidenceByIds(anyCollection());
        assertEquals((long) cap * 10, summary.getDeleted());
        // The run "completed" only because the cap stopped it - it must say so, so an
        // operator never mistakes a bounded run for a finished sweep.
        assertEquals(Boolean.TRUE, summary.getPartialWork());
        assertTrue(summary.getMessage().contains("batch cap"));
        // The strip phase always runs when evidence retention is on; it stops after the
        // first (empty) batch, so it can never compete with the delete phase's budget.
        verify(violationRepository, times(1)).findStripCandidates(any(), any(), any(), any(PageRequest.class));
    }

    // ── holds, live sessions and the lock ─────────────────────────────────────

    @Test
    void heldAndLiveSessionsAreFilteredBeforeAnyWrite() {
        givenSettings(true, false, 90, 90, 500);
        when(violationRepository.countByDetectedAtBefore(any())).thenReturn(3L);
        when(violationRepository.countProtectedByHoldOrLiveSession(any(), any(), any())).thenReturn(3L);
        // SQL is expected to have excluded them; this proves the Java re-check too.
        when(violationRepository.findEvidenceCandidates(any(), any(), any(), any(PageRequest.class)))
                .thenReturn(List.of(
                        candidate(1L, 1L, HOLD_FUTURE, ProctoringSession.SessionStatus.TERMINATED),
                        candidate(2L, 2L, null, ProctoringSession.SessionStatus.IN_PROGRESS),
                        candidate(3L, 3L, null, ProctoringSession.SessionStatus.APPROVED)))
                .thenReturn(List.of());
        when(violationRepository.findStripCandidates(any(), any(), any(), any(PageRequest.class)))
                .thenReturn(List.of());

        EvidenceCleanupRunSummary summary = service.runCleanup(Boolean.FALSE);

        assertEquals(EvidenceRetentionService.MODE_EXECUTED, summary.getMode());
        assertEquals(3L, summary.getProtectedByHoldOrLiveSession());
        assertEquals(0L, summary.getDeleted());
        verify(violationRepository, never()).deleteEvidenceByIds(anyCollection());
        verify(sessionRepository, never()).markEvidencePurged(anyList(), any());
    }

    @Test
    void filterEligibleKeepsTerminalRowsAndDropsHeldAndLiveOnes() {
        LocalDateTime now = LocalDateTime.of(2026, 10, 6, 3, 0);
        List<EvidenceCandidate> filtered = EvidenceRetentionService.filterEligible(List.of(
                candidate(1L, 1L, null, ProctoringSession.SessionStatus.TERMINATED),
                candidate(2L, 1L, HOLD_PAST, ProctoringSession.SessionStatus.COMPLETED),
                candidate(3L, 1L, HOLD_FUTURE, ProctoringSession.SessionStatus.TERMINATED),
                candidate(4L, 1L, null, ProctoringSession.SessionStatus.IN_PROGRESS),
                candidate(5L, 1L, null, ProctoringSession.SessionStatus.RECONNECTED),
                candidate(6L, 1L, null, null),
                candidate(null, 1L, null, ProctoringSession.SessionStatus.TERMINATED)), now);

        assertEquals(List.of(1L, 2L), filtered.stream().map(c -> c.violationId()).toList());
    }

    @Test
    void aBusyLockSkipsTheRunEntirely() {
        givenSettings(true, false, 90, 90, 500);
        when(violationRepository.countByDetectedAtBefore(any())).thenReturn(4L);
        when(violationRepository.countProtectedByHoldOrLiveSession(any(), any(), any())).thenReturn(0L);
        // doReturn/doThrow: a plain when(...) would re-enter the always-free stub
        // installed in @BeforeEach (tryRunLocked(null) -> NPE).
        doReturn(false).when(cleanupLock).tryRunLocked(any());

        EvidenceCleanupRunSummary summary = service.runCleanup(Boolean.FALSE);

        assertEquals(EvidenceRetentionService.MODE_SKIPPED_LOCKED, summary.getMode());
        assertEquals(0L, summary.getDeleted());
        verify(violationRepository, never()).findEvidenceCandidates(any(), any(), any(), any());
        verifyNoInteractions(auditLogService);
    }

    // ── audit trail, idempotency and failures ─────────────────────────────────

    @Test
    void anExecutedRunThatChangedSomethingWritesOneAuditEvent() {
        givenSettings(true, false, 90, 90, 500);
        when(violationRepository.countByDetectedAtBefore(any())).thenReturn(1L);
        when(violationRepository.countProtectedByHoldOrLiveSession(any(), any(), any())).thenReturn(0L);
        when(violationRepository.findEvidenceCandidates(any(), any(), any(), any(PageRequest.class)))
                .thenReturn(List.of(candidate(1L, 1L, null, ProctoringSession.SessionStatus.TERMINATED)));
        when(violationRepository.deleteEvidenceByIds(anyCollection())).thenReturn(1);
        when(sessionRepository.markEvidencePurged(anyList(), any())).thenReturn(1);
        when(violationRepository.findStripCandidates(any(), any(), any(), any(PageRequest.class)))
                .thenReturn(List.of());

        service.runCleanup(Boolean.FALSE);

        verify(auditLogService, times(1)).logEvent(
                eq("system"), eq("SYSTEM"), eq("EVIDENCE"), eq((String) null),
                eq("EVIDENCE_CLEANUP_RUN"), any(), any(), eq((String) null), eq((String) null),
                eq("Retention policy"));
    }

    @Test
    void aReRunOfACompletedSweepChangesNothingAndAuditsNothing() {
        givenSettings(true, false, 90, 90, 500);
        when(violationRepository.countByDetectedAtBefore(any())).thenReturn(0L);
        when(violationRepository.countStripCandidatesBetween(any(), any()))
                .thenReturn(0L);
        when(violationRepository.countProtectedByHoldOrLiveSession(any(), any(), any())).thenReturn(0L);
        when(violationRepository.findEvidenceCandidates(any(), any(), any(), any(PageRequest.class)))
                .thenReturn(List.of());
        when(violationRepository.findStripCandidates(any(), any(), any(), any(PageRequest.class)))
                .thenReturn(List.of());

        EvidenceCleanupRunSummary summary = service.runCleanup(Boolean.FALSE);

        assertEquals(EvidenceRetentionService.MODE_EXECUTED, summary.getMode());
        assertEquals(0L, summary.getDeleted());
        assertEquals(0L, summary.getStripped());
        assertFalse(summary.getMessage().contains("event row(s) deleted"));
        assertTrue(summary.getMessage().contains("nothing was eligible"));
        verify(violationRepository, never()).deleteEvidenceByIds(anyCollection());
        verifyNoInteractions(auditLogService);
    }

    /**
     * A green "completed" tick must not read as "the records were removed". When nothing
     * was eligible the summary says exactly that (the failure the ticket reported).
     */
    @Test
    void anExecutedRunThatChangedNothingSaysSo() {
        givenSettings(true, false, 90, 90, 500);
        when(violationRepository.countByDetectedAtBefore(any())).thenReturn(0L);
        when(violationRepository.countStripCandidatesBetween(any(), any())).thenReturn(0L);
        when(violationRepository.countProtectedByHoldOrLiveSession(any(), any(), any())).thenReturn(0L);
        when(violationRepository.findEvidenceCandidates(any(), any(), any(), any(PageRequest.class)))
                .thenReturn(List.of());
        when(violationRepository.findStripCandidates(any(), any(), any(), any(PageRequest.class)))
                .thenReturn(List.of());

        EvidenceCleanupRunSummary summary = service.runCleanup(Boolean.FALSE);

        assertEquals(EvidenceRetentionService.MODE_EXECUTED, summary.getMode());
        assertTrue(summary.getMessage().startsWith("Cleanup run completed: nothing was eligible"));
        assertEquals(Boolean.FALSE, summary.getPartialWork());
        assertEquals(0L, summary.getDeleted());
        assertEquals(0L, summary.getStripped());
    }

    /** A dry run must be explicit that it wrote nothing, before it quotes any counts. */
    @Test
    void aDryRunSaysThatNothingWasChanged() {
        givenSettings(true, false, 10, 90, 500);
        when(violationRepository.countByDetectedAtBefore(any())).thenReturn(3L);
        when(violationRepository.countStripCandidatesBetween(any(), any())).thenReturn(5L);
        when(violationRepository.countProtectedByHoldOrLiveSession(any(), any(), any())).thenReturn(1L);

        EvidenceCleanupRunSummary summary = service.runCleanup(Boolean.TRUE);

        assertEquals(EvidenceRetentionService.MODE_DRY_RUN, summary.getMode());
        assertTrue(summary.getMessage().contains("nothing was changed"));
        assertTrue(summary.getMessage().contains("3 row(s)"));
        assertTrue(summary.getMessage().contains("5 row(s)"));
        assertEquals(0L, summary.getDeleted());
        assertEquals(0L, summary.getStripped());
    }

    @Test
    void aFailedRunIsReportedInsteadOfSwallowed() {
        givenSettings(true, false, 90, 90, 500);
        when(violationRepository.countByDetectedAtBefore(any())).thenReturn(1L);
        when(violationRepository.countProtectedByHoldOrLiveSession(any(), any(), any())).thenReturn(0L);
        doThrow(new IllegalStateException("lock backend down")).when(cleanupLock).tryRunLocked(any());

        EvidenceCleanupRunSummary summary = service.runCleanup(Boolean.FALSE);

        assertEquals(EvidenceRetentionService.MODE_FAILED, summary.getMode());
        assertTrue(summary.getMessage().contains("lock backend down"));
        assertEquals(EvidenceRetentionService.MODE_FAILED, service.getLastRun().getMode());
        // A broken sweep must be visible in the audit trail, not only in the log file -
        // otherwise a completed scheduler tick looks identical to a clean one.
        verify(auditLogService, times(1)).logEvent(
                eq("system"), eq("SYSTEM"), eq("EVIDENCE"), eq((String) null),
                eq("EVIDENCE_CLEANUP_RUN"), any(), any(), eq((String) null), eq((String) null),
                eq("Retention policy"));
    }

    @Test
    void aSettingsReadFailureIsReportedAsFailed() {
        when(systemSettingRepository.findById(1)).thenThrow(new IllegalStateException("db down"));
        ReflectionTestUtils.setField(service, "fallbackEvidenceRetentionDays", 90L);
        ReflectionTestUtils.setField(service, "fallbackLogRetentionDays", 90L);

        EvidenceCleanupRunSummary summary = service.runCleanup(null);

        assertEquals(EvidenceRetentionService.MODE_FAILED, summary.getMode());
        verifyNoInteractions(violationRepository, cleanupLock);
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private void givenSettings(boolean enabled, boolean dryRun, int evidenceDays, int logDays, int batch) {
        SystemSetting setting = new SystemSetting();
        setting.setProctoringEvidenceCleanupEnabled(enabled);
        setting.setProctoringEvidenceCleanupDryRun(dryRun);
        setting.setProctoringEvidenceRetentionDays(evidenceDays);
        setting.setProctoringLogRetentionDays(logDays);
        setting.setProctoringEvidenceCleanupBatch(batch);
        when(systemSettingRepository.findById(1)).thenReturn(Optional.of(setting));
    }

    private static EvidenceCandidate candidate(Long violationId, Long sessionId, LocalDateTime holdUntil,
            ProctoringSession.SessionStatus status) {
        return new EvidenceCandidate(violationId, sessionId, holdUntil, status, null, null, null);
    }
}
