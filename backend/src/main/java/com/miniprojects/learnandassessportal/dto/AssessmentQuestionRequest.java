package com.miniprojects.learnandassessportal.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentQuestionRequest {
    private String title;
    private String description;
    private String difficulty; // EASY, MEDIUM, HARD
    private String inputFormat;
    private String outputFormat;
    private String constraints;
    private String sampleInput;
    private String sampleOutput;
    private String starterCode;
    private List<String> options;
    private String correctAnswer;
    private String sectionName;
    private Boolean multipleAnswer;
    /** Explicit question type: SINGLE_ANSWER, MULTIPLE_ANSWER, or FILL_BLANK. */
    private String questionType;
    private Integer marks;
    private List<TestCaseRequest> testCases;
    /** Hidden per-question Linux verifier script (CHECK|id|PASS|FAIL|message). */
    private String verificationScript;
}
