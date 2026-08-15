package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentResultSettingsRequest {
    private Integer passMarks;
    private Integer negativeMarking;
    private Integer questionCount;
    private Integer attemptLimit;
    private String resultVisibility;   // IMMEDIATE | MANUAL
    private Boolean showProctoringInfo;
    private Boolean showDetailedResult;
}
