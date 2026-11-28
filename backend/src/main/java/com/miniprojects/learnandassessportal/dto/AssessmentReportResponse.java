package com.miniprojects.learnandassessportal.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.miniprojects.learnandassessportal.security.UrlEncryptionService;
import lombok.Data;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Instructor-facing per-student assessment report: result summary, per-question
 * submissions with expected outputs, proctoring session details and violations
 * (with captured evidence screenshots when enabled).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentReportResponse {
    private Long assessmentId;

    @JsonProperty("encryptedId")
    public String getEncryptedId() {
        return UrlEncryptionService.encryptAssessmentStatic(this.assessmentId);
    }
    private String assessmentTitle;
    private String assessmentDescription;
    private String courseTitle;
    private String assessmentStatus;
    private LocalDateTime scheduledAt;
    private LocalDateTime slotStartAt;
    private LocalDateTime slotEndAt;
    private LocalDateTime submittedAt;
    private Integer durationMinutes;
    private String venue;
    private Integer passMarks;
    private Integer attemptLimit;
    private String resultVisibility;

    private Integer studentId;
    private String studentName;
    private String studentEmail;
    private String rollNumber;
    private String department;
    private String program;
    private String year;
    private String semester;
    private String avatarUrl;

    private AssessmentResultResponse result;
    private ProctoringDetailsDto proctoring;
    private List<ReportQuestionDetail> questions;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReportQuestionDetail {
        private Long questionId;
        /**
         * Section identity of this question (Assessment -> Section -> Question).
         * Nullable only for legacy questions with no section FK, so a reader can group
         * every question under the section it was served in and never mix sections.
         */
        private Long sectionId;
        private String sectionTitle;
        private Integer sectionDisplayOrder;
        /** Question max marks, so a section-wise review shows marks and not just a percentage. */
        private Integer marks;
        /** Correct answer (null for coding questions) — lets an instructor verify an MCQ/multi-answer/fill-blank response at a glance. */
        private String correctAnswer;
        private String questionTitle;
        private String difficulty;
        private String description;
        private String inputFormat;
        private String outputFormat;
        private String constraints;
        private String sampleInput;
        private String sampleOutput;
        private String starterCode;
        private List<ExpectedTestCase> expectedTestCases;

        private Long submissionId;
        private String sourceCode;
        private String language;
        private Integer visibleTestsPassed;
        private Integer hiddenTestsPassed;
        private Integer totalTestCases;
        private Integer totalPassed;
        private Double score;
        private String status;
        private String output;
        private String error;
        private LocalDateTime submittedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ExpectedTestCase {
        private Long testCaseId;
        private String input;
        private String expectedOutput;
        private Boolean hidden;
        private Integer testCaseOrder;
    }
}
