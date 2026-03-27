package com.miniprojects.learnandassessportal.dto;

import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AnalyzeFrameRequest {
    private String frameBase64;
    private String frameId;
    private String clientTimestamp;
}
