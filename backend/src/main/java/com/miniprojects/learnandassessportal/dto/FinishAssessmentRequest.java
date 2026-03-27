package com.miniprojects.learnandassessportal.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class FinishAssessmentRequest {
    private Long assessmentId;
    private Integer userId;
    // Map of questionId -> { sourceCode, language }
    private Map<Long, QuestionCode> submissions;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuestionCode {
        private String sourceCode;
        private String language;
    }
}
