package com.miniprojects.learnandassessportal.util;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentCategory;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.AssessmentType;

/**
 * Single source of truth for the question format a bulk upload / question editor
 * accepts.
 *
 * <p>Every caller that needs to know "is this Coding, MCQ or Linux?" — the CSV
 * template generator, the section-scoped CSV parser, the legacy assessment-wide
 * parser, the section DTO the instructor UI renders, and the manual add/edit
 * question validation — must resolve it here. Previously each of those sites
 * carried its own copy of the category/type substring rules, so a section's
 * advertised format could disagree with the format the server validated against.
 *
 * <p>A section's OWN category/type always wins. The assessment-level category/type is
 * only a fallback for sections that configure neither, preserving the legacy
 * single-section behaviour.
 */
public final class QuestionFormatResolver {

    public static final String CODING = "coding";
    public static final String MCQ = "mcq";
    public static final String LINUX = "linux";

    private static final String[] MCQ_MARKERS = {"mcq", "objective", "multiple choice"};
    private static final String[] LINUX_CATEGORY_MARKERS = {"linux"};
    private static final String[] LINUX_TYPE_MARKERS = {"linux", "command line", "system administration"};

    private QuestionFormatResolver() {}

    /** Format for an assessment-level category/type pair. */
    public static String fromAssessment(Assessment assessment) {
        if (assessment == null) return CODING;
        return fromNames(nameOf(assessment.getCategory()), nameOf(assessment.getType()));
    }

    /**
     * Format configured on a section, falling back to the assessment's own category/type
     * when the section configures neither.
     */
    public static String fromSection(AssessmentSection section, Assessment fallbackAssessment) {
        if (section == null) return fromAssessment(fallbackAssessment);
        String configured = fromNullable(section.getCategory(), section.getType());
        return configured != null ? configured : fromAssessment(fallbackAssessment);
    }

    /**
     * Resolves a section's format WITHOUT any fallback, so callers that already have an
     * assessment-level mode can decide how to apply it.
     *
     * @return {@code null} when the section configures neither a category nor a type,
     *         meaning "use the caller's fallback".
     */
    public static String fromNullable(AssessmentCategory category, AssessmentType type) {
        String categoryName = nameOf(category);
        String typeName = nameOf(type);
        if (categoryName.isBlank() && typeName.isBlank()) return null;
        return fromNames(categoryName, typeName);
    }

    private static String fromNames(String categoryName, String typeName) {
        if (containsAny(categoryName, MCQ_MARKERS) || containsAny(typeName, MCQ_MARKERS)) return MCQ;
        if (containsAny(categoryName, LINUX_CATEGORY_MARKERS) || containsAny(typeName, LINUX_TYPE_MARKERS)) {
            return LINUX;
        }
        return CODING;
    }

    private static boolean containsAny(String haystack, String... needles) {
        for (String needle : needles) {
            if (haystack.contains(needle)) return true;
        }
        return false;
    }

    private static String nameOf(AssessmentCategory category) {
        if (category == null || category.getName() == null) return "";
        return category.getName().toLowerCase();
    }

    private static String nameOf(AssessmentType type) {
        if (type == null || type.getName() == null) return "";
        return type.getName().toLowerCase();
    }
}
