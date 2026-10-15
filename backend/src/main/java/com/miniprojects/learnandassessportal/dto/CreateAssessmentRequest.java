package com.miniprojects.learnandassessportal.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateAssessmentRequest {
    private String title;
    private String description;
    private Integer courseId;
    private Long levelId;
    private Long categoryId;
    private Long typeId;
    private String allowedCompilers;
    private LocalDateTime scheduledAt;
    private Integer durationMinutes;
    private String venue;
    private Integer totalSlots;
    private Integer capacityPerSlot;
    private LocalDate slotStartDate;
    private LocalDate slotEndDate;
    private Integer slotStartHour;
    private Integer slotEndHour;
    private Integer passMarks;
    private Double negativeMarking;
    private Integer questionCount;
    private Integer marksPerQuestion;
    private Integer partialCredit;
    private Integer attemptLimit;
    private String resultVisibility;
    private Boolean codeReviewCriteriaEnabled;
    private Double codeReviewMinPercentage;
    private Double codeReviewMaxPercentage;
    private Boolean codeReviewRequireAllTests;
    private Boolean codeReviewRequireCleanCode;
    private String codeReviewCriteriaRules;
    private List<AssessmentQuestionRequest> questions;
    private ProctoringPolicyRequest proctoringPolicy;
}
