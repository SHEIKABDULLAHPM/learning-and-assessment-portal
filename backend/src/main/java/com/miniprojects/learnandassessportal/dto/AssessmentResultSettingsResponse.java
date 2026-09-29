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
    /** Configured passing criterion as a PERCENTAGE (0-100) of the total marks. */
    private Integer passMarks;
    /** The same criterion expressed in absolute marks, derived from totalMarks × passMarks%. */
    private Integer passingMarks;
    private Double negativeMarking;
    private Integer questionCount;
    /** questionCount capped at the question bank — the questions a student actually answers. */
    private Integer questionsPerAttempt;
    private Integer marksPerQuestion;
    private Integer partialCredit;
    private Integer totalMarks;
    private Integer attemptLimit;
    private String resultVisibility;   // IMMEDIATE | MANUAL
}
