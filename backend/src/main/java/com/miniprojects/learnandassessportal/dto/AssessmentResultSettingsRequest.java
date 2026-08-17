package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentResultSettingsRequest {
    private Integer passMarks;
    private Double negativeMarking;
    /** Total marks for a full attempt (coding assessments). Marks per question is auto-derived from this ÷ questions per attempt. */
    private Integer totalMarks;
    private Integer questionCount;
    private Integer marksPerQuestion;
    private Integer partialCredit;
    private Integer attemptLimit;
    private String resultVisibility;   // IMMEDIATE | MANUAL
    private Boolean showProctoringInfo;
    private Boolean showDetailedResult;
}
