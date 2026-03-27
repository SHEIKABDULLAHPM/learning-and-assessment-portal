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
}
