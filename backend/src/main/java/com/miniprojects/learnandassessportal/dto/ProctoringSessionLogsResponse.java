package com.miniprojects.learnandassessportal.dto;

import lombok.*;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProctoringSessionLogsResponse {
    private String sessionId;
    private Long assessmentId;
    private Integer studentId;
    private String status;
    private Integer totalViolations;
    private Integer totalWarnings;
    private LocalDateTime startedAt;
    private LocalDateTime endedAt;
    private List<ProctoringViolationDto> logs;

    /** Durable total (severity counters), independent of how many rows survive retention. */
    private Long totalEvents;

    /** Set when evidence was removed by the retention policy. */
    private String evidenceNotice;
}
