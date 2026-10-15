package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateCodeReviewRequest {
    private String title;
    private String codeSnippet;
    private String language;
    private String reason;
    private Integer courseId;
    private Integer instructorId;
    private Long assessmentId;
    private Long resultId;
    private Long questionId;
    private Integer questionNumber;
    private String questionTitle;
}
