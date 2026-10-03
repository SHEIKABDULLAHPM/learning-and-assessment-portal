package com.miniprojects.learnandassessportal.dto;

import com.miniprojects.learnandassessportal.model.CodeReviewStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CodeReviewResponse {
    private Long id;
    private String title;
    private String codeSnippet;
    private String language;
    private String reason;
    private CodeReviewStatus status;
    
    private Integer studentId;
    private String studentName;
    private String studentEmail;
    private String studentAvatarUrl;

    private Integer instructorId;
    private String instructorName;
    private String instructorEmail;

    private Integer courseId;
    private String courseTitle;

    private Long assessmentId;
    private String assessmentTitle;
    private Long resultId;

    private Double testScore;
    private Double testMaxScore;
    private Double testPercentage;
    private Boolean testPassed;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    private int messageCount;
    private String latestMessageSnippet;
    private String latestMessageSenderName;
    private LocalDateTime latestMessageAt;

    @Builder.Default
    private List<CodeReviewMessageDTO> messages = new ArrayList<>();

    @Builder.Default
    private List<TestSubmissionSummary> testSubmissions = new ArrayList<>();

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TestSubmissionSummary {
        private Long submissionId;
        private Long questionId;
        private String questionTitle;
        private String language;
        private String sourceCode;
        private Integer totalTestCases;
        private Integer totalPassed;
        private Double score;
        private String status;
    }
}
