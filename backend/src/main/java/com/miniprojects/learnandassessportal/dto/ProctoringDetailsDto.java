package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProctoringDetailsDto {
    private String sessionId;
    private String status;
    private String ipAddress;
    private String os;
    private String browser;
    private String device;
    private String devicePlatform;
    private String screenResolution;
    private String timezone;
    private LocalDateTime startedAt;
    private LocalDateTime endedAt;
    private Long durationSeconds;
    private Integer tabSwitchCount;
    private Integer fullscreenExitCount;
    private Integer totalViolations;
    private Integer totalWarnings;
    private List<ProctoringViolationDto> events;

    // ------------------------------------------------------------------
    // Durable facts (survive the retention sweep that deletes violation rows)
    // ------------------------------------------------------------------

    /** Per-severity event counts maintained at violation time, e.g. {"HIGH": 3}. */
    private Map<String, Integer> violationsBySeverity;

    /** Total events ever recorded for this session (sum of the severity counters). */
    private Long totalEvents;

    /** True once this session hit a policy threshold (max violations / risk / tab limit). */
    private Boolean thresholdReached;

    /** Reason that finally terminated this session, kept after the rows are purged. */
    private String terminationReason;

    private LocalDateTime terminatedAt;

    /** Non-null once every violation row of this session was deleted by the sweep. */
    private LocalDateTime evidencePurgedAt;

    /** True when at least one event still carries an evidence payload. */
    private Boolean evidenceAvailable;

    /**
     * Set when evidence was removed by the retention policy so the report can say
     * "Evidence expired and removed according to retention policy" instead of rendering
     * an empty list with no explanation. Null when there is nothing to disclose.
     */
    private String evidenceNotice;
}
