package com.miniprojects.learnandassessportal.dto;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentCategory;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.AssessmentType;
import com.miniprojects.learnandassessportal.util.QuestionFormatResolver;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Lightweight, serialization-safe representation of an {@link AssessmentSection}.
 * Resolves lazy Hibernate proxies to plain values so Jackson never has to touch a
 * proxy (which previously 500'd on the {@code hibernateLazyInitializer}) and never
 * recurses back into the section list (the {@code assessment} reference is a flat
 * {@code {id, title}} pair).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SectionResponse {
    private Long sectionId;
    private String title;
    private String description;
    private SimpleRef category;
    private SimpleRef type;
    private Integer displayOrder;
    private String navigationMode;
    private Boolean enabled;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private AssessmentRef assessment;
    /** Question format this section accepts for bulk upload: "coding" | "mcq" | "linux". */
    private String questionFormat;
    /** Number of questions currently filed under this section. */
    private Long questionCount;

    /** Lightweight {id, name} ref used by the UI (e.g. SectionManager icon heuristic). */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SimpleRef {
        private Long id;
        private String name;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AssessmentRef {
        private Long assessmentId;
        private String title;
    }

    public static SectionResponse from(AssessmentSection s) {
        return from(s, null);
    }

    /**
     * @param questionCount number of questions bound to this section (nullable when the
     *                      caller does not need the count).
     */
    public static SectionResponse from(AssessmentSection s, Long questionCount) {
        Assessment assessment = s.getAssessment();
        AssessmentCategory category = s.getCategory();
        AssessmentType type = s.getType();
        return new SectionResponse(
                s.getSectionId(),
                s.getTitle(),
                s.getDescription(),
                category != null ? new SimpleRef(category.getCategoryId(), category.getName()) : null,
                type != null ? new SimpleRef(type.getTypeId(), type.getName()) : null,
                s.getDisplayOrder(),
                s.getNavigationMode() != null ? s.getNavigationMode().name() : null,
                s.getEnabled(),
                s.getCreatedAt(),
                s.getUpdatedAt(),
                assessment != null ? new AssessmentRef(assessment.getAssessmentId(), assessment.getTitle()) : null,
                questionFormatFor(s),
                questionCount
        );
    }

    /**
     * Resolves a section's bulk-upload question format from its own category/type, so the
     * client never has to re-derive it (and never drifts from the server's validation).
     * Shared with the CSV template generator and parser — see {@link QuestionFormatResolver}.
     */
    public static String questionFormatFor(AssessmentSection s) {
        return QuestionFormatResolver.fromSection(s, s != null ? s.getAssessment() : null);
    }

}