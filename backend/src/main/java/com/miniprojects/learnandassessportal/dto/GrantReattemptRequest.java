package com.miniprojects.learnandassessportal.dto;

import lombok.Data;

@Data
public class GrantReattemptRequest {
    private Long assessmentId;
    private Integer studentId;
    private String reason;
}
