package com.miniprojects.learnandassessportal.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TimeExtensionResponse {
    private Long extensionId;
    private Long attemptId;
    private LocalDateTime originalDeadline;
    private Integer extensionMinutes;
    private LocalDateTime newDeadline;
    private String reason;
    private String grantedBy;
    private LocalDateTime grantedAt;
    private Boolean isLatest;
    private String extensionScope;
    private Long slotId;
}