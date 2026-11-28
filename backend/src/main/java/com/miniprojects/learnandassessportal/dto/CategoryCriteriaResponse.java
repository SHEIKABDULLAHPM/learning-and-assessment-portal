package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * What the instructor-configuration endpoint returns: every category this assessment
 * actually uses, with its size (question count and available marks) and the criterion the
 * instructor has set for it. {@code configured=false} means the category participates in
 * grading but never blocks the paper.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CategoryCriteriaResponse {

    private Long assessmentId;
    private String assessmentTitle;
    /** True as soon as at least one REQUIRED criterion exists — the paper is category-gated. */
    private Boolean categoryGatingEnabled;
    /** The overall pass percentage that applies while no criterion is configured. */
    private Integer overallPassPercentage;
    @Builder.Default
    private List<Item> categories = new ArrayList<>();

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Item {
        private Long categoryId;
        private String categoryName;
        private Integer questionCount;
        private Double maxMarks;
        private Double passingPercentage;
        private Boolean required;
        /** passingPercentage x maxMarks — the marks the student must reach. */
        private Double minimumMarks;
        private Boolean configured;
    }
}
