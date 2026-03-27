package com.miniprojects.learnandassessportal.dto;

import lombok.Data;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentCodeRunResponse {
    private Long questionId;
    private String status;       // PASSED, PARTIAL, FAILED, ERROR
    private Integer totalTests;
    private Integer passedTests;
    private Double score;
    private List<TestCaseResult> testResults;
    private String output;
    private String error;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TestCaseResult {
        private Long testCaseId;
        private Integer testCaseOrder;
        private Boolean isHidden;
        private Boolean passed;
        private String expectedOutput;
        private String actualOutput;
    }
}
