package com.miniprojects.learnandassessportal.dto;

import lombok.*;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AnalyzeFrameResponse {
    private String sessionId;
    private Long processingMs;
    private Integer totalViolations;
    private List<ProctoringViolationDto> violations;
    // Continuous identity verification status reported by the AI engine
    // (live webcam matched against the profile photo / registered capture).
    private Boolean identityVerified;
    private Boolean identityMatch;
    private Double identityConfidence;
    // Dynamic sample-rate governor parameters: adapts the frontend capture interval
    // based on engine load, active lease count, and in-flight queue depth.
    private Long nextIntervalMs;
    private Integer queueLength;
    private String governorState;
}
