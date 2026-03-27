package com.miniprojects.learnandassessportal.dto;

import lombok.*;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EndProctoringSessionResponse {
    private String sessionId;
    private String status;
    private Integer totalViolations;
    private LocalDateTime endedAt;
}
