package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProctoringDetailsDto {
    private String sessionId;
    private String status;
    private String ipAddress;
    private String os;
    private String browser;
    private String device;
    private String devicePlatform;
    private String screenResolution;
    private String timezone;
    private LocalDateTime startedAt;
    private LocalDateTime endedAt;
    private Long durationSeconds;
    private Integer tabSwitchCount;
    private Integer fullscreenExitCount;
    private Integer totalViolations;
    private Integer totalWarnings;
    private List<ProctoringViolationDto> events;
}
