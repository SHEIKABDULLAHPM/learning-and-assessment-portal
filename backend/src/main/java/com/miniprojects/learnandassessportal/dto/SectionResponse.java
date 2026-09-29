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

    // ---------------------------------------------------------------------
    // Per-section settings. Null means "inherit the assessment-level value",
    // so the UI can show each section's own effective configuration and
    // never apply one section's settings to another.
    // ---------------------------------------------------------------------

    /** Max marks for THIS section. Null = inherit/derive from its questions' marks. */
    private Double maxMarks;
    /** Negative-marking percentage for THIS section. Null = inherit the assessment's value. */
    private Double negativeMarking;
    /** Instructor-configured marks per question for THIS section. Null = inherit each question's own marks. */
    private Integer marksPerQuestion;
    /** How many questions THIS section contributes per attempt. Null = inherit the assessment's question_count. */
    private Integer questionsPerAttempt;
    /** Time limit for THIS section in minutes. Null = no section-specific limit. */
    private Integer timeLimitMinutes;
    /** Passing criteria (marks) for THIS section. Null = inherit the assessment's pass_marks. */
    private Double passMarks;
    /** Randomize question selection/order for THIS section. Null = inherit the proctoring policy. */
    private Boolean questionRandomizationEnabled;
    /** Optional window from which THIS section becomes available. */
    private LocalDateTime availableFrom;
    /** Optional window after which THIS section is no longer available. */
    private LocalDateTime availableTo;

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
                questionCount,
                s.getMaxMarks(),
                s.getNegativeMarking(),
                s.getMarksPerQuestion(),
                s.getQuestionsPerAttempt(),
                s.getTimeLimitMinutes(),
                s.getPassMarks(),
                s.getQuestionRandomizationEnabled(),
                s.getAvailableFrom(),
                s.getAvailableTo()
        );
    }

    /**
     * Resolves a section's question format from its own category/type, so the client never
     * has to re-derive it (and never drifts from the server's validation).
     *
     * <p>Delegates to {@link AssessmentSection#getQuestionFormat()} rather than re-deriving
     * here, so the DTO and the raw-entity serialization can never disagree — they are the
     * two shapes the same client reads the format from. Shared with the CSV template
     * generator and parser — see {@link QuestionFormatResolver}.
     */
    public static String questionFormatFor(AssessmentSection s) {
        return s == null ? null : s.getQuestionFormat();
    }

}