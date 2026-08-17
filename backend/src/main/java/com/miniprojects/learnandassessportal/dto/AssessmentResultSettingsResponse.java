package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentResultSettingsResponse {
    private Long assessmentId;
    private Integer passMarks;
    private Double negativeMarking;
    private Integer questionCount;
    private Integer marksPerQuestion;
    private Integer partialCredit;
    private Integer totalMarks;
    private Integer attemptLimit;
    private String resultVisibility;   // IMMEDIATE | MANUAL
    private Boolean showProctoringInfo;
    private Boolean showDetailedResult;
}
