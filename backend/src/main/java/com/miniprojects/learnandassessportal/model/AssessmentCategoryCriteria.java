package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * One instructor-configured passing criterion for one assessment CATEGORY.
 *
 * <p>Category-wise passing is deliberately OPT-IN: an assessment with no criteria rows
 * keeps the historical overall rule ({@code percentage >= pass_marks}). The moment at least
 * one row exists the paper is graded per category and the overall verdict requires every
 * REQUIRED category to pass — a strong category can never compensate for a weak one.
 *
 * <p>The row stores only the CONFIGURATION (which category, at what percentage, required or
 * not). The marks, counts and statuses a student was actually graded against are frozen
 * into {@code assessment_results.grading_snapshot_json} at finish time, so editing or
 * deleting a row here can never rewrite a finalized result.
 */
@Entity
@Table(name = "assessment_category_criteria", uniqueConstraints = {
    @UniqueConstraint(name = "uq_category_criteria_assessment_category",
            columnNames = {"assessment_id", "category_id"})
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class AssessmentCategoryCriteria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long criteriaId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assessment_id", nullable = false)
    @JsonIgnoreProperties({"questions", "sections", "proctoringPolicy", "instructor", "course"})
    private Assessment assessment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    @JsonIgnoreProperties({"types"})
    private AssessmentCategory category;

    /** Passing percentage for this category, 0-100 inclusive. */
    @Column(name = "passing_percentage", nullable = false)
    private Double passingPercentage;

    /**
     * Whether failing this category fails the whole paper. All rows the configuration UI
     * writes are required; the flag exists so a category can be shown with a target
     * percentage while staying advisory.
     */
    @Column(name = "required", nullable = false)
    @Builder.Default
    private Boolean required = Boolean.TRUE;

    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Builder.Default
    private LocalDateTime updatedAt = LocalDateTime.now();

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
