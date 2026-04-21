package com.miniprojects.learnandassessportal.dto;

import lombok.Data;

@Data
public class RequestReattemptRequest {
    private Long assessmentId;
    private String reason;
}
