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
    private String cpuTime;      // seconds (max across test cases), from Judge0
    private String memory;       // KB (max across test cases), from Judge0

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TestCaseResult {
        private Long testCaseId;
        private Integer testCaseOrder;
        private Boolean isHidden;
        private Boolean passed;
        private Boolean skipped;
        private String expectedOutput;
        private String actualOutput;
        private String cpuTime;      // seconds, this test case only (from Judge0)
        private String memory;       // KB, this test case only (from Judge0)
    }
}
