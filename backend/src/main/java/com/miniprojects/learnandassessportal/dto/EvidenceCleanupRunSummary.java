package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Result of one proctoring evidence-retention run. Returned by the manual admin trigger
 * and kept in memory as "last run" for {@code GET /api/admin/evidence-cleanup/status}.
 *
 * <p>A dry run reports the exact counts it *would* change; an executed run reports what it
 * actually changed. Both carry the cutoffs that were applied so an operator can reconcile
 * the numbers against the SQL.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EvidenceCleanupRunSummary {

    /** DRY_RUN, EXECUTED, SKIPPED_DISABLED or SKIPPED_LOCKED. */
    private String mode;

    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
    private Long durationMs;

    private Boolean enabled;
    private Boolean dryRun;
    private Integer evidenceRetentionDays;
    private Integer logRetentionDays;
    private LocalDateTime evidenceCutoff;
    private LocalDateTime logCutoff;
    private Integer batch;

    /** Rows past the log-retention cutoff (minus held/live ones) that a run would delete. */
    private Long deleteCandidates;

    /** Rows outside the evidence window but inside the log window that a run would strip. */
    private Long stripCandidates;

    /** Rows the sweep must not touch because of a hold or a live session. */
    private Long protectedByHoldOrLiveSession;

    /** Actual work performed (0 on a dry run). */
    private Long deleted;
    private Long stripped;
    private Long sessionsPurged;

    /**
     * True when the per-phase batch cap ended a phase with a full batch still eligible -
     * i.e. the run "completed" but did not process the whole population. An operator must
     * not read {@code EXECUTED} as "everything was removed" while this is set.
     */
    private Boolean partialWork;

    private String message;
}
