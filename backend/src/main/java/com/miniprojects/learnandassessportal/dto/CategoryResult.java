package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One CATEGORY's result inside a paper.
 *
 * <p>The category is the unit an instructor sets a passing criterion on (Coding, MCQ,
 * Linux, …), so it is also the unit a result has to report. Every number here is produced
 * by the server's single scoring core: a category's marks are the AGGREGATE
 * ({@code Σ obtained marks ÷ Σ maximum marks}) of every question in every section that
 * belongs to that category — never an average of per-question or per-section percentages,
 * and never a blend across categories.
 *
 * <p>{@code status} is one of {@code PASSED}, {@code FAILED}, {@code PENDING} (required
 * grading incomplete), {@code NOT_ATTEMPTED} (no marks available and nothing answered) or
 * {@code NOT_APPLICABLE} (the paper has no question in this category). A category with no
 * criterion configured reports {@code configured=false} and never blocks the paper.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CategoryResult {
    private Long categoryId;
    /** Null for questions whose section has no category ("Uncategorized"). */
    private String categoryName;
    /** Questions the student was served in this category (answered or not). */
    private Integer questionCount;
    private Double obtainedMarks;
    private Double maxMarks;
    /** obtained / max, clamped 0-100. Null when the category carries no marks. */
    private Double percentage;
    /** The configured passing percentage, or null when no criterion is configured. */
    private Double passingPercentage;
    /** Marks required to pass, derived from passingPercentage x maxMarks. */
    private Double minimumMarks;
    /** Whether failing this category fails the paper. */
    private Boolean required;
    private Boolean configured;
    /** PASSED | FAILED | PENDING | NOT_ATTEMPTED | NOT_APPLICABLE */
    private String status;
    private Integer correct;
    private Integer wrong;
    private Integer unanswered;
    private Integer ungraded;
}
