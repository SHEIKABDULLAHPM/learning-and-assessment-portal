package com.miniprojects.learnandassessportal.dto;

import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StartProctoringSessionRequest {
    private Long assessmentId;
    private Integer studentId;
    private String referenceEmbedding;
    private Boolean webcamReady;
    private Boolean screenReady;
    private String deviceHash;
    private String userAgent;
    private String platform;
    private String screenResolution;
    private String timezone;
}
