package com.miniprojects.learnandassessportal.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentCodeSubmitRequest {
    private Long assessmentId;
    private Long questionId;
    private Integer userId;
    private String sourceCode;
    private String language;
}
