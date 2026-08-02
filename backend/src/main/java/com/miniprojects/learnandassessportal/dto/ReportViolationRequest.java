package com.miniprojects.learnandassessportal.dto;

import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportViolationRequest {
    private String sessionId;
    private Integer studentId;
    private Long assessmentId;
    private String violationType;
    private String severity;
    private Double confidence;
    private String details;
    private String frameId;
    /** Optional evidence screenshot from the caller (JSON: {"webcam": "...", "screen": "..."}). */
    private String screenshotData;
    private String detectedAt;
}
