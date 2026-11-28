package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * Instructor's category passing criteria for one assessment.
 *
 * <p>The list is the COMPLETE desired set: an omitted category has its criterion removed.
 * Validation is server-side and authoritative (0-100 inclusive, an existing category, no
 * duplicate category in one request) — the settings UI mirrors it only so the instructor
 * gets immediate feedback.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CategoryCriteriaRequest {

    @Builder.Default
    private List<Item> criteria = new ArrayList<>();

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Item {
        private Long categoryId;
        private Double passingPercentage;
        @Builder.Default
        private Boolean required = Boolean.TRUE;
    }
}
