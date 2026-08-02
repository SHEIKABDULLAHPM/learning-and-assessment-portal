package com.miniprojects.learnandassessportal.dto;

import lombok.*;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProctoringViolationDto {
    private String violationType;
    private String severity;
    private Double confidence;
    private String details;
    private String frameId;
    /** Evidence screenshot JSON: {"webcam": "data:image/...", "screen": "data:image/..."} */
    private String screenshotData;
    private LocalDateTime timestamp;
    private Integer studentId;
    private String studentName;
}
