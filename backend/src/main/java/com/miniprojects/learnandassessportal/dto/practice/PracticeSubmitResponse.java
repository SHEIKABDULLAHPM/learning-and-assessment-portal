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
public class PracticeSubmitResponse {
    private Long submissionId;
    private String status;
    private Integer passedTestCases;
    private Integer totalTestCases;
    private Double executionTime;
    private Long memoryUsage;
    private String error;
    private List<PracticeRunResponse.PublicTestCaseResult> publicResults;
    private Long cooldownSeconds;
    private Long retryAfter;
    private Long remainingSeconds;
    private String code;
}
