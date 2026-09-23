package com.miniprojects.learnandassessportal.dto.practice;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PracticeRunResponse {
    private String status;
    private Integer passedTestCases;
    private Integer totalTestCases;
    private List<PublicTestCaseResult> publicResults;
    private String error;
    private Double executionTime;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PublicTestCaseResult {
        private Long testCaseId;
        private Integer testCaseOrder;
        private Boolean passed;
        private Boolean isHidden;
        private String input;
        private String expectedOutput;
        private String actualOutput;
        private String executionTime;
        private String error;
    }
}
