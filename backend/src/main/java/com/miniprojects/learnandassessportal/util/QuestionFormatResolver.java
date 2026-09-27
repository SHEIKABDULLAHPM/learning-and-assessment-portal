package com.miniprojects.learnandassessportal.util;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentCategory;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.AssessmentType;

import java.util.Collection;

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
 *
 * <p>Authoring (add/edit question, CSV upload) and the RUNTIME gates (code run, code
 * submission, the Linux container routes, the Linux grader, the scoring denominator)
 * all resolve through this class, so the format a question is AUTHORED against can
 * never disagree with the format it is RUN, GRADED and SCORED as.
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
     * Format for a single question: the format of the section that OWNS the question,
     * falling back to the assessment's own category/type for legacy questions that
     * predate sections.
     *
     * <p>This is the resolver every RUNTIME gate must use. Previously the code editor,
     * the code-submission path, the Linux container routes, the Linux grader and the
     * scoring denominator all called {@link #fromAssessment(Assessment)}, so one
     * assessment-level category/type decided the format of every section — a Linux
     * section inside a Coding-typed assessment was unreachable and never graded, and a
     * Coding section inside a Linux-typed assessment had no editor. The draw, the
     * per-section clock, availability and the section result grouping were already
     * section-scoped, so those two layers could disagree about the same question.
     */
    public static String fromQuestion(AssessmentQuestion question) {
        if (question == null) return CODING;
        return fromSection(question.getSection(), question.getAssessment());
    }

    /**
     * Whether the Linux environment / Linux grader applies to this assessment: either
     * the assessment itself is Linux, or ANY of its sections is.
     *
     * <p>Used by the assessment-scoped Linux routes (container start/status/exec and
     * the marked-sheet grader). Those are inherently per-assessment resources — a
     * student gets one container for the whole attempt — so the correct question is
     * "does this assessment contain a Linux section at all", not "what is the single
     * assessment-level format". Per-question grading still uses
     * {@link #fromQuestion(AssessmentQuestion)} to decide WHICH questions are graded.
     *
     * <p>A single-section Linux assessment behaves exactly as before: its own section
     * resolves to Linux, so this returns true.
     */
    public static boolean isLinuxCapable(Assessment assessment, Collection<AssessmentSection> sections) {
        if (assessment == null) return false;
        if (LINUX.equals(fromAssessment(assessment))) return true;
        if (sections == null) return false;
        for (AssessmentSection section : sections) {
            if (section == null) continue;
            if (LINUX.equals(fromSection(section, assessment))) return true;
        }
        return false;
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
