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
    private LocalDateTime timestamp;
    private Integer studentId;
    private String studentName;
}
