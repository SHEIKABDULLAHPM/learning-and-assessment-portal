package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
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

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public enum NavigationMode {
        /** Student may access any available section in any order. */
        FREE,
        /** Student must complete previous section(s) before the next becomes available. */
        SEQUENTIAL
    }
}
