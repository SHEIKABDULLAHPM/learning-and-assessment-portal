package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.EvidenceCandidate;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Truncates the proctoring VIOLATION LOG data.
 *
 * <p>The retention sweep ({@link EvidenceRetentionService}) removes log rows only
 * once they fall outside the configured log-retention window. There is no way to
 * clear the log outright - which is what an operator needs when the log must be
 * truncated (a demo/dev environment, a data-minimisation request, or reclaiming
 * the bulky evidence payloads of finished sessions).
 *
 * <p>What a purge does, and deliberately does not do:
 *
 * <ul>
 *   <li><b>Removes</b> the violation EVENT rows - the log data itself: the
 *       violation type, severity, timestamp, details and the screenshot evidence.</li>
 *   <li><b>Keeps</b> the durable per-session counters by default, so the
 *       historical totals in the report stay truthful - the same contract the
 *       retention sweep's delete phase honours. {@code resetCounters} opts into
 *       zeroing them as well, for a genuinely empty slate.</li>
 *   <li><b>Protects</b> sessions under a compliance hold and LIVE sessions, so a
 *       purge can never destroy evidence of an exam that is still running. Both
 *       guards can be overridden explicitly ({@code includeLive}).</li>
 *   <li><b>Never</b> touches attempts, bookings, results, attendance or the
 *       proctoring sessions themselves - only the violation rows.</li>
 * </ul>
 *
 * <p>Deliberately NOT class-level {@code @Transactional}: the delete runs in
 * bounded batches, each its own transaction, so a large purge commits in steps
 * instead of one enormous transaction.
 */
@Service
@RequiredArgsConstructor
public class ViolationLogPurgeService {

    private static final Logger log = LoggerFactory.getLogger(ViolationLogPurgeService.class);

    /** Bounded batches per phase, mirroring the retention sweep's cap. */
    static final int MAX_BATCHES = 20;
    /** Rows per statement. */
    static final int BATCH_SIZE = 500;

    /** Sessions that must not be purged: an exam is still running. */
    private static final List<ProctoringSession.SessionStatus> LIVE_STATUSES = List.of(
            ProctoringSession.SessionStatus.APPROVED,
            ProctoringSession.SessionStatus.IN_PROGRESS,
            ProctoringSession.SessionStatus.INTERRUPTED,
            ProctoringSession.SessionStatus.RECONNECTED);

    private final ProctoringViolationRepository violationRepository;
    private final ProctoringSessionRepository sessionRepository;
    private final AuditLogService auditLogService;

    /**
     * Truncates the violation log.
     *
     * @param assessmentId limit the purge to one assessment; {@code null} = all
     * @param includeLive  also purge rows of live / held sessions
     * @param resetCounters also zero the durable per-session counters
     * @param dryRun       report what would happen and change nothing
     * @param actorEmail   who asked for it (for the audit trail)
     */
    public PurgeSummary purge(Long assessmentId, boolean includeLive, boolean resetCounters,
                              boolean dryRun, String actorEmail) {
        LocalDateTime now = LocalDateTime.now();

        long total = violationRepository.countAll(assessmentId);
        long protectedRows = violationRepository.countProtectedFromPurge(
                assessmentId, now, LIVE_STATUSES, includeLive);

        if (dryRun) {
            String scope = assessmentId == null ? "all assessments" : ("assessment " + assessmentId);
            return new PurgeSummary(
                    "DRY_RUN",
                    total,
                    protectedRows,
                    0,
                    0,
                    false,
                    "Dry run - nothing was changed. " + total + " violation log row(s) across "
                            + scope + " would be removed"
                            + (protectedRows > 0 ? (", " + protectedRows + " protected row(s) would be kept.") : ".")
                            + (resetCounters ? " The durable per-session counters would also be reset." : ""));
        }

        int deleted = 0;
        int batches = 0;
        boolean partial = false;
        Set<Long> affectedSessionIds = new LinkedHashSet<>();

        for (int batch = 0; batch < MAX_BATCHES; batch++) {
            List<EvidenceCandidate> candidates = violationRepository.findPurgeCandidates(
                    assessmentId, now, LIVE_STATUSES, includeLive, PageRequest.of(0, BATCH_SIZE));
            if (candidates.isEmpty()) {
                break;
            }
            List<Long> ids = new ArrayList<>(candidates.size());
            for (EvidenceCandidate candidate : candidates) {
                ids.add(candidate.violationId());
                affectedSessionIds.add(candidate.sessionId());
            }
            deleted += violationRepository.deleteEvidenceByIds(ids);
            batches++;
            if (candidates.size() < BATCH_SIZE) {
                break;
            }
            if (batch == MAX_BATCHES - 1) {
                // The last allowed batch came back full: the cap, not the data,
                // ended the purge. Say so instead of reporting a finished job.
                partial = true;
            }
        }

        int countersReset = 0;
        if (resetCounters && !affectedSessionIds.isEmpty()) {
            countersReset = sessionRepository.resetViolationCounters(affectedSessionIds);
        }

        // Sessions whose rows are all gone are "evidence purged" for the report.
        if (!affectedSessionIds.isEmpty()) {
            sessionRepository.markEvidencePurged(affectedSessionIds, now);
        }

        String scope = assessmentId == null ? "all assessments" : ("assessment " + assessmentId);
        String message = "Removed " + deleted + " violation log row(s) across " + scope + "."
                + (protectedRows > 0 ? (" " + protectedRows + " protected row(s) were kept.") : "")
                + (resetCounters ? (" " + countersReset + " session counter set(s) were reset.") : "")
                + (partial ? " The batch cap was reached - run it again to finish." : "");

        auditLogService.logEvent(
                actorEmail == null ? "unknown" : actorEmail,
                "ADMIN",
                "EVIDENCE",
                assessmentId == null ? "ALL" : String.valueOf(assessmentId),
                "VIOLATION_LOG_PURGE",
                Map.of("totalRows", total, "protectedRows", protectedRows,
                        "includeLive", includeLive, "resetCounters", resetCounters),
                Map.of("deleted", deleted, "sessionsAffected", affectedSessionIds.size(),
                        "countersReset", countersReset, "partialWork", partial),
                null,
                null,
                "Violation log purge");

        log.warn("Admin {} purged the violation log: deleted={} protected={} countersReset={} partial={}",
                actorEmail, deleted, protectedRows, countersReset, partial);

        return new PurgeSummary("EXECUTED", total, protectedRows, deleted,
                countersReset, partial, message);
    }

    /**
     * The outcome of a purge.
     *
     * @param mode          {@code DRY_RUN} or {@code EXECUTED}
     * @param totalRows     the violation log population in scope
     * @param protectedRows rows skipped because their session is held or live
     * @param deleted       rows actually removed
     * @param countersReset session counter sets zeroed
     * @param partialWork   true when the batch cap, not the data, ended the purge
     * @param message       a human-readable summary
     */
    public record PurgeSummary(
            String mode,
            long totalRows,
            long protectedRows,
            int deleted,
            int countersReset,
            boolean partialWork,
            String message) {
    }
}
