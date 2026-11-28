package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.miniprojects.learnandassessportal.util.QuestionFormatResolver;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * A section within an Assessment. One assessment can contain multiple sections,
 * each with its own category, type, and display order.
 *
 * Architecture:
 * Assessment 1 ──── * Sections
 * Section 1 ──── * Questions
 *
 * Sections support two navigation modes:
 * - FREE: Student can access any available section in any order.
 * - SEQUENTIAL: Student must complete previous sections before the next is accessible.
 */
@Entity
@Table(name = "assessment_sections", uniqueConstraints = {
    @UniqueConstraint(name = "uq_section_assessment_order", columnNames = {"assessment_id", "display_order"})
})
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentSection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long sectionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assessment_id", nullable = false)
    @JsonIgnoreProperties({"questions", "sections", "proctoringPolicy", "instructor"})
    private Assessment assessment;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    /** Category for this section (e.g., Coding, MCQ, Linux). Nullable for backward compat. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    @JsonIgnoreProperties({"types"})
    private AssessmentCategory category;

    /** Type for this section. Nullable for backward compat. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "type_id")
    @JsonIgnoreProperties({"category"})
    private AssessmentType type;

    /** Deterministic display order within the assessment (1-based). */
    @Column(name = "display_order", nullable = false)
    @Builder.Default
    private Integer displayOrder = 1;

    /** Navigation mode for this section: FREE or SEQUENTIAL. */
    @Enumerated(EnumType.STRING)
    @Column(name = "navigation_mode", nullable = false, length = 20)
    @Builder.Default
    private NavigationMode navigationMode = NavigationMode.FREE;

    /** Whether this section is active/enabled. */
    @Column(nullable = false)
    @Builder.Default
    private Boolean enabled = true;

    // ---------------------------------------------------------------------
    // Per-section settings.
    //
    // A multi-section assessment is ONE assessment with MULTIPLE INDEPENDENTLY
    // CONFIGURED SECTIONS. These columns are deliberately NULLABLE: a null value
    // means "inherit the assessment-level setting", so single-section assessments
    // keep their current behavior untouched and a section only diverges from the
    // assessment once an explicit override is set for THAT section.
    // ---------------------------------------------------------------------

    /** Max marks for THIS section. Null = inherit / derive from the section's question marks. */
    @Column(name = "max_marks")
    private Double maxMarks;

    /** Negative-marking percentage for THIS section. Null = inherit the assessment's value. */
    @Column(name = "negative_marking")
    private Double negativeMarking;

    /** Instructor-configured marks per question for THIS section. Null = inherit each question's own marks. */
    @Column(name = "marks_per_question")
    private Integer marksPerQuestion;

    /** How many questions THIS section contributes per attempt. Null = inherit the assessment's question_count. */
    @Column(name = "questions_per_attempt")
    private Integer questionsPerAttempt;

    /** Time limit for THIS section, in minutes. Null = no section-specific limit. */
    @Column(name = "time_limit_minutes")
    private Integer timeLimitMinutes;

    /** Passing criteria (marks) for THIS section. Null = inherit the assessment's pass_marks. */
    @Column(name = "pass_marks")
    private Double passMarks;

    /** Whether questions are randomly ordered/selected for THIS section. Null = inherit the proctoring policy. */
    @Column(name = "question_randomization_enabled")
    private Boolean questionRandomizationEnabled;

    /** Optional window during which THIS section becomes available to the student. */
    @Column(name = "available_from")
    private LocalDateTime availableFrom;

    /** Optional window after which THIS section is no longer available to the student. */
    @Column(name = "available_to")
    private LocalDateTime availableTo;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * Derived, NOT a column: the question format this section accepts
     * ("coding" | "mcq" | "linux"), resolved from its OWN category/type and falling back
     * to the assessment's when the section configures neither.
     *
     * <p>This mirrors {@code SectionResponse.questionFormatFor} so that BOTH the section
     * endpoints and any endpoint returning raw sections (notably the student-facing
     * assessment payload the exam shell reads) report the identical value.
     *
     * <p>It has to live here as well: the exam shell picks the code editor / Linux terminal
     * / MCQ panel from {@code section.questionFormat}, and when the field was absent the
     * client silently fell back to the single assessment-level category — which is exactly
     * the bug that made a Coding section inside an MCQ-typed assessment unanswerable in the
     * UI even though the server-side gate was already fixed.
     */
    @Transient
    public String getQuestionFormat() {
        return QuestionFormatResolver.fromSection(this, getAssessment());
    }

    public enum NavigationMode {
        /** Student may access any available section in any order. */
        FREE,
        /** Student must complete previous section(s) before the next becomes available. */
        SEQUENTIAL
    }
}
