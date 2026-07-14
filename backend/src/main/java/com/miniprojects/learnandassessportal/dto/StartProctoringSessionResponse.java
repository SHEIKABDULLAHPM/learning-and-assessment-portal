package com.miniprojects.learnandassessportal.dto;

import lombok.*;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StartProctoringSessionResponse {
    private String sessionId;
    private Long assessmentId;
    private Integer studentId;
    private String status;
    private LocalDateTime startedAt;
    private Integer remainingMinutes;
}
