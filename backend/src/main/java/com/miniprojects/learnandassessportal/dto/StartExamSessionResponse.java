package com.miniprojects.learnandassessportal.dto;

import lombok.*;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StartExamSessionResponse {
    private String sessionId;
    private String status;
    private LocalDateTime startedAt;
    private String sessionToken;
    private Integer remainingMinutes;
    /**
     * Absolute server deadline expressed as epoch milliseconds (UTC). The client
     * ticks its countdown from this single anchor, so a refresh, a late status
     * update or a truncated {@code remainingMinutes} can never restart or shift
     * the timer. Null/0 means "no deadline could be resolved".
     */
    private Long deadlineEpochMs;
    /** Seconds remaining at issue time — exact companion to the deadline. */
    private Long remainingSeconds;
}
