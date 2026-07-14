package com.miniprojects.learnandassessportal.dto;

import lombok.*;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StartApprovedSessionResponse {
    private String sessionId;
    private String status;
    private LocalDateTime startedAt;
    private String sessionToken;
    private Integer remainingMinutes;
}
