package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.EvidenceCandidate;
import com.miniprojects.learnandassessportal.dto.EvidenceCleanupRunSummary;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.model.SystemSetting;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
import com.miniprojects.learnandassessportal.repository.SystemSettingRepository;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Production retention policy for proctoring evidence.
 *
 * <p>Evidence ({@code screenshot_data} + {@code details}) and the event rows that carry it
 * live in the same table, so this sweep has two independent knobs:</p>
 *
 * <ul>
 *   <li><b>Log retention</b> - delete the whole {@code proctoring_violations} row once it is
 *       older than {@code system_settings.proctoring_log_retention_days}.</li>
 *   <li><b>Evidence retention</b> - strip the bulky payloads but keep the event (type,
 *       severity, detected_at) once it is older than
 *       {@code system_settings.proctoring_evidence_retention_days} but still inside the log
 *       window.</li>
 * </ul>
 *
 * <p>Both default to 90 days, which reproduces the pre-retention behaviour exactly (rows
 * were deleted at 90 days and nothing was ever stripped). Because the payloads live in the
 * row, images can never outlive the event: if an operator configures evidence retention
 * longer than log retention, the row deletion wins and no strip is reported.</p>
 *
 * <p>Safety rules enforced here (and pinned by tests):</p>
 * <ul>
 *   <li>bounded batches ({@code batch} rows per statement, {@link #MAX_BATCHES_PER_PHASE}
 *       batches per phase) - never one unbounded transaction;</li>
 *   <li>dry-run mode that reports exact counts and writes nothing;</li>
 *   <li>no deletes while a session is live or under a compliance hold
 *       ({@code proctoring_sessions.hold_until});</li>
 *   <li>cross-instance locking via {@link EvidenceCleanupLock} so the scheduled sweep and a
 *       manual admin trigger cannot run concurrently;</li>
 *   <li>idempotent: re-running a completed sweep finds no candidates;</li>
 *   <li>honest reporting: an {@code EXECUTED} run says what it actually changed (or that
 *       nothing was eligible), carries {@code partialWork} when the batch cap stopped a
 *       phase early, and both a run that wrote and a run that FAILED write an
 *       {@code EVIDENCE_CLEANUP_RUN} audit event - a completed scheduler tick is never
 *       proof that every row was removed.</li>
 * </ul>
 *
 * <p>Enforcement, risk scores and reports are unaffected: they read the durable counters on
 * {@code proctoring_sessions}, which this sweep never lowers.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EvidenceRetentionService {

    /** Sessions that are still in flight - their evidence is never touched. */
    public static final Set<ProctoringSession.SessionStatus> LIVE_STATUSES = Set.of(
            ProctoringSession.SessionStatus.APPROVED,
            ProctoringSession.SessionStatus.IN_PROGRESS,
            ProctoringSession.SessionStatus.INTERRUPTED,
            ProctoringSession.SessionStatus.RECONNECTED);

    /** Per phase (delete / strip) so one run can never grow unbounded. */
    static final int MAX_BATCHES_PER_PHASE = 20;
    static final int DEFAULT_RETENTION_DAYS = 90;
    static final int DEFAULT_BATCH = 500;
    static final int MAX_BATCH = 5000;
    static final int SETTINGS_ROW_ID = 1;

    /** Disclosure text used by the instructor report when evidence is gone. */
    public static final String EVIDENCE_NOTICE =
            "Evidence expired and removed according to retention policy.";

    public static final String MODE_DRY_RUN = "DRY_RUN";
    public static final String MODE_EXECUTED = "EXECUTED";
    public static final String MODE_SKIPPED_DISABLED = "SKIPPED_DISABLED";
    public static final String MODE_SKIPPED_LOCKED = "SKIPPED_LOCKED";
    public static final String MODE_FAILED = "FAILED";

    /** Seed defaults used only when the singleton settings row does not exist yet. */
    @Value("${proctoring.evidence-retention-days:90}")
    private long fallbackEvidenceRetentionDays;

    @Value("${proctoring.log-retention-days:90}")
    private long fallbackLogRetentionDays;

    private final SystemSettingRepository systemSettingRepository;
    private final ProctoringViolationRepository violationRepository;
    private final ProctoringSessionRepository sessionRepository;
    private final EvidenceCleanupLock cleanupLock;
    private final AuditLogService auditLogService;

    private volatile EvidenceCleanupRunSummary lastRun;

    /** The 03:00 Asia/Kolkata sweep (the container TZ is Asia/Kolkata). */
    @Scheduled(cron = "0 0 3 * * *")
    public void runScheduled() {
        runCleanup(null);
    }

    /**
     * @param dryRunOverride {@code TRUE}/{@code FALSE} to force the mode (admin trigger),
     *                       {@code null} to honour {@code system_settings}.
     */
    public EvidenceCleanupRunSummary runCleanup(Boolean dryRunOverride) {
        LocalDateTime startedAt = AssessmentSlotTimeUtil.nowDateTime();
        long startNanos = System.nanoTime();

        RetentionPolicy policy;
        try {
            policy = resolvePolicy();
        } catch (RuntimeException ex) {
            log.error("Cannot resolve the proctoring retention policy - cleanup skipped", ex);
            EvidenceCleanupRunSummary failed = record(
                    EvidenceCleanupRunSummary.builder().startedAt(startedAt), startNanos,
                    MODE_FAILED, false, "Cannot read system settings: " + ex.getMessage(),
                    null, null, null, 0L, 0L, 0L, 0L, 0L, 0L, DEFAULT_BATCH, false);
            auditRun(MODE_FAILED, null, null, 0L, 0L, 0L, false, failed.getMessage());
            return failed;
        }

        boolean dryRun = dryRunOverride != null ? dryRunOverride : policy.dryRun();
        LocalDateTime evidenceCutoff = policy.evidenceDays() > 0
                ? startedAt.minusDays(policy.evidenceDays()) : null;
        LocalDateTime logCutoff = policy.logDays() > 0
                ? startedAt.minusDays(policy.logDays()) : null;

        if (!policy.enabled()) {
            log.info("Proctoring evidence cleanup is disabled in system settings");
            return record(EvidenceCleanupRunSummary.builder().startedAt(startedAt), startNanos,
                    MODE_SKIPPED_DISABLED, dryRun,
                    "Proctoring evidence cleanup is disabled in system settings.",
                    policy, evidenceCutoff, logCutoff, 0L, 0L, 0L, 0L, 0L, 0L, policy.batch(), false);
        }

        // ---- plan: exact counts, identical for dry and real runs -------------------
        long deleteCandidates = logCutoff == null ? 0
                : violationRepository.countByDetectedAtBefore(logCutoff);
        long stripCandidates = 0L;
        if (evidenceCutoff != null) {
            stripCandidates = logCutoff == null
                    ? violationRepository.countStripCandidatesBefore(evidenceCutoff)
                    : violationRepository.countStripCandidatesBetween(logCutoff, evidenceCutoff);
        }
        LocalDateTime protectedCutoff = newer(evidenceCutoff, logCutoff);
        long protectedCount = protectedCutoff == null ? 0
                : violationRepository.countProtectedByHoldOrLiveSession(
                        protectedCutoff, startedAt, LIVE_STATUSES);

        if (dryRun) {
            log.info("Proctoring evidence cleanup DRY RUN: {} row(s) to delete, {} row(s) to strip, "
                            + "{} protected by hold/live session (logCutoff={}, evidenceCutoff={})",
                    deleteCandidates, stripCandidates, protectedCount, logCutoff, evidenceCutoff);
            return record(EvidenceCleanupRunSummary.builder().startedAt(startedAt), startNanos,
                    MODE_DRY_RUN, true,
                    "Dry run - nothing was changed. Would delete " + deleteCandidates
                            + " row(s) and strip " + stripCandidates + " row(s).",
                    policy, evidenceCutoff, logCutoff, deleteCandidates, stripCandidates,
                    protectedCount, 0L, 0L, 0L, policy.batch(), false);
        }

        Counters counters = new Counters();
        boolean ran;
        try {
            ran = cleanupLock.tryRunLocked(
                    () -> executePhases(policy, evidenceCutoff, logCutoff, startedAt, counters));
        } catch (RuntimeException ex) {
            log.error("Proctoring evidence cleanup failed", ex);
            EvidenceCleanupRunSummary failed = record(
                    EvidenceCleanupRunSummary.builder().startedAt(startedAt), startNanos,
                    MODE_FAILED, false, "Cleanup failed: " + ex.getMessage(),
                    policy, evidenceCutoff, logCutoff, deleteCandidates, stripCandidates,
                    protectedCount, counters.deleted, counters.stripped, counters.sessionsPurged,
                    policy.batch(), counters.partial);
            auditRun(MODE_FAILED, logCutoff, evidenceCutoff, counters.deleted, counters.stripped,
                    counters.sessionsPurged, counters.partial, failed.getMessage());
            return failed;
        }

        if (!ran) {
            return record(EvidenceCleanupRunSummary.builder().startedAt(startedAt), startNanos,
                    MODE_SKIPPED_LOCKED, false,
                    "Another cleanup run holds the lock - nothing was changed.",
                    policy, evidenceCutoff, logCutoff, deleteCandidates, stripCandidates,
                    protectedCount, 0L, 0L, 0L, policy.batch(), false);
        }

        boolean changed = counters.deleted > 0 || counters.stripped > 0;
        if (changed) {
            log.info("Proctoring evidence cleanup deleted {} row(s), stripped {} row(s), "
                            + "marked {} session(s) purged",
                    counters.deleted, counters.stripped, counters.sessionsPurged);
        }

        // A "completed" run is not proof that everything was removed: the summary must
        // say what actually changed, and must say so when the batch cap stopped the sweep
        // short of the eligible population.
        String message;
        if (changed) {
            message = "Cleanup run completed: " + counters.deleted + " event row(s) deleted, "
                    + counters.stripped + " stripped, " + counters.sessionsPurged
                    + " session(s) marked purged.";
        } else {
            message = "Cleanup run completed: nothing was eligible to remove - 0 deleted, "
                    + "0 stripped, 0 purged.";
        }
        if (counters.partial) {
            message += " The batch cap stopped this run before all eligible rows were "
                    + "processed - run it again to continue.";
        }
        // Audited only when the run actually wrote (an idempotent no-op re-run stays
        // silent, as documented) - failures are audited separately on their own path.
        if (changed) {
            auditRun(MODE_EXECUTED, logCutoff, evidenceCutoff, counters.deleted, counters.stripped,
                    counters.sessionsPurged, counters.partial, "removed");
        }

        return record(EvidenceCleanupRunSummary.builder().startedAt(startedAt), startNanos,
                MODE_EXECUTED, false, message,
                policy, evidenceCutoff, logCutoff, deleteCandidates, stripCandidates,
                protectedCount, counters.deleted, counters.stripped, counters.sessionsPurged,
                policy.batch(), counters.partial);
    }

    /**
     * One {@code EVIDENCE_CLEANUP_RUN} audit event for a run that actually wrote - and
     * now also for a run that FAILED, so a broken sweep is visible in the audit trail
     * instead of only in the log file. Best-effort: an audit failure never converts a
     * finished sweep into an API error.
     */
    private void auditRun(String mode, LocalDateTime logCutoff, LocalDateTime evidenceCutoff,
            long deleted, long stripped, long sessionsPurged, boolean partial, String note) {
        Map<String, Object> details = new HashMap<>();
        details.put("mode", mode);
        details.put("logCutoff", String.valueOf(logCutoff));
        details.put("evidenceCutoff", String.valueOf(evidenceCutoff));
        details.put("note", String.valueOf(note));
        Map<String, Object> results = new HashMap<>();
        results.put("deleted", deleted);
        results.put("stripped", stripped);
        results.put("sessionsPurged", sessionsPurged);
        if (partial) {
            results.put("partial", Boolean.TRUE);
        }
        try {
            auditLogService.logEvent(
                    "system",
                    "SYSTEM",
                    "EVIDENCE",
                    null,
                    "EVIDENCE_CLEANUP_RUN",
                    details,
                    results,
                    null,
                    null,
                    "Retention policy");
        } catch (RuntimeException ex) {
            log.warn("Could not write the EVIDENCE_CLEANUP_RUN audit event: {}", ex.getMessage());
        }
    }

    /**
     * Runs both phases in bounded batches. Delete runs first so rows that are past both
     * cutoffs are removed once (a strip on rows about to be deleted would be wasted work);
     * whatever survives the delete phase is then stripped if it is outside the evidence
     * window.
     */
    private void executePhases(RetentionPolicy policy, LocalDateTime evidenceCutoff,
            LocalDateTime logCutoff, LocalDateTime now, Counters counters) {
        int batchSize = policy.batch();

        // Phase 1 - delete events past the log retention window.
        if (logCutoff != null) {
            for (int batch = 0; batch < MAX_BATCHES_PER_PHASE; batch++) {
                List<EvidenceCandidate> candidates = violationRepository.findEvidenceCandidates(
                        logCutoff, now, LIVE_STATUSES, PageRequest.of(0, batchSize));
                if (candidates.isEmpty()) {
                    break;
                }
                List<EvidenceCandidate> eligible = filterEligible(candidates, now);
                if (eligible.isEmpty()) {
                    // SQL already filters these, so an empty result means no progress is
                    // possible - stop rather than spin through the remaining batches.
                    break;
                }
                List<Long> ids = eligible.stream().map(c -> c.violationId()).toList();
                List<Long> sessionIds = eligible.stream()
                        .map(c -> c.sessionId()).distinct().toList();
                counters.deleted += violationRepository.deleteEvidenceByIds(ids);
                counters.sessionsPurged += sessionRepository.markEvidencePurged(sessionIds, now);
                if (candidates.size() < batchSize) {
                    break;
                }
                if (batch == MAX_BATCHES_PER_PHASE - 1) {
                    // The last allowed batch came back full: the cap, not the data, ended
                    // this phase. Say so instead of reporting a finished sweep.
                    counters.partial = true;
                }
            }
        }

        // Phase 2 - strip evidence from rows that survive (inside the log window, outside
        // the evidence window). No-op when evidence retention >= log retention, because
        // every such row was already deleted in phase 1.
        if (evidenceCutoff != null) {
            for (int batch = 0; batch < MAX_BATCHES_PER_PHASE; batch++) {
                List<EvidenceCandidate> candidates = violationRepository.findStripCandidates(
                        evidenceCutoff, now, LIVE_STATUSES, PageRequest.of(0, batchSize));
                if (candidates.isEmpty()) {
                    break;
                }
                List<EvidenceCandidate> eligible = filterEligible(candidates, now);
                if (eligible.isEmpty()) {
                    break;
                }
                List<Long> ids = eligible.stream().map(c -> c.violationId()).toList();
                counters.stripped += violationRepository.stripEvidenceByIds(ids, now);
                if (candidates.size() < batchSize) {
                    break;
                }
                if (batch == MAX_BATCHES_PER_PHASE - 1) {
                    counters.partial = true;
                }
            }
        }
    }

    /**
     * Second, Java-side check of the hold and live-session guards, applied to every
     * candidate immediately before it is written away. The SQL already excludes them; this
     * makes the rule explicit (and testable) instead of relying on a query nobody can read
     * from a stack trace.
     */
    static List<EvidenceCandidate> filterEligible(List<EvidenceCandidate> candidates, LocalDateTime now) {
        return candidates.stream()
                .filter(candidate -> candidate != null && candidate.violationId() != null)
                .filter(candidate -> candidate.holdUntil() == null
                        || !candidate.holdUntil().isAfter(now))
                .filter(candidate -> candidate.sessionStatus() != null
                        && !LIVE_STATUSES.contains(candidate.sessionStatus()))
                .toList();
    }

    /** Authoritative settings; {@code system_settings} wins, the property is only a seed. */
    public RetentionPolicy resolvePolicy() {
        SystemSetting settings = systemSettingRepository.findById(SETTINGS_ROW_ID).orElse(null);
        if (settings == null) {
            return new RetentionPolicy(true, false,
                    clampDays(fallbackEvidenceRetentionDays, DEFAULT_RETENTION_DAYS),
                    clampDays(fallbackLogRetentionDays, DEFAULT_RETENTION_DAYS),
                    DEFAULT_BATCH);
        }
        boolean enabled = settings.getProctoringEvidenceCleanupEnabled() == null
                || settings.getProctoringEvidenceCleanupEnabled();
        boolean dryRun = Boolean.TRUE.equals(settings.getProctoringEvidenceCleanupDryRun());
        int evidenceDays = settings.getProctoringEvidenceRetentionDays() == null
                ? clampDays(fallbackEvidenceRetentionDays, DEFAULT_RETENTION_DAYS)
                : settings.getProctoringEvidenceRetentionDays();
        int logDays = settings.getProctoringLogRetentionDays() == null
                ? clampDays(fallbackLogRetentionDays, DEFAULT_RETENTION_DAYS)
                : settings.getProctoringLogRetentionDays();
        int batch = settings.getProctoringEvidenceCleanupBatch() == null
                ? DEFAULT_BATCH
                : Math.max(1, Math.min(settings.getProctoringEvidenceCleanupBatch(), MAX_BATCH));
        return new RetentionPolicy(enabled, dryRun, evidenceDays, logDays, batch);
    }

    public EvidenceCleanupRunSummary getLastRun() {
        return lastRun;
    }

    private static int clampDays(long value, int fallback) {
        if (value <= 0) {
            return (int) value; // 0/negative = disabled, passed through on purpose
        }
        return value > Integer.MAX_VALUE ? fallback : (int) value;
    }

    private static LocalDateTime newer(LocalDateTime a, LocalDateTime b) {
        if (a == null) {
            return b;
        }
        if (b == null) {
            return a;
        }
        return a.isAfter(b) ? a : b;
    }

    private EvidenceCleanupRunSummary record(
            EvidenceCleanupRunSummary.EvidenceCleanupRunSummaryBuilder builder,
            long startNanos,
            String mode,
            boolean dryRunRequested,
            String message,
            RetentionPolicy policy,
            LocalDateTime evidenceCutoff,
            LocalDateTime logCutoff,
            Long deleteCandidates,
            Long stripCandidates,
            Long protectedCount,
            Long deleted,
            Long stripped,
            Long sessionsPurged,
            Integer batch,
            boolean partialWork) {
        LocalDateTime finishedAt = AssessmentSlotTimeUtil.nowDateTime();
        EvidenceCleanupRunSummary summary = builder
                .mode(mode)
                .finishedAt(finishedAt)
                .durationMs((System.nanoTime() - startNanos) / 1_000_000)
                .enabled(policy == null || policy.enabled())
                .dryRun(dryRunRequested)
                .evidenceRetentionDays(policy == null ? null : policy.evidenceDays())
                .logRetentionDays(policy == null ? null : policy.logDays())
                .evidenceCutoff(evidenceCutoff)
                .logCutoff(logCutoff)
                .batch(batch)
                .deleteCandidates(deleteCandidates)
                .stripCandidates(stripCandidates)
                .protectedByHoldOrLiveSession(protectedCount)
                .deleted(deleted)
                .stripped(stripped)
                .sessionsPurged(sessionsPurged)
                .partialWork(partialWork)
                .message(message)
                .build();
        this.lastRun = summary;
        return summary;
    }

    private static final class Counters {
        private long deleted;
        private long stripped;
        private long sessionsPurged;
        /** True when the batch cap stopped a phase with a full batch still on the table. */
        private boolean partial;
    }

    /**
     * Immutable settings snapshot. {@code evidenceDays}/{@code logDays} of {@code <= 0}
     * disable that phase (the historical opt-out convention used by the booking sweep).
     */
    public record RetentionPolicy(boolean enabled, boolean dryRun, int evidenceDays, int logDays, int batch) {
    }
}
