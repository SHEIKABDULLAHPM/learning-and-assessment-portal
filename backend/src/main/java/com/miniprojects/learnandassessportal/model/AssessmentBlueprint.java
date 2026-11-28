package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * V096 {@code assessment_blueprints} header. A blueprint is a versioned, optional
 * target specification for one assessment. Only an {@code ACTIVE} blueprint
 * influences question selection; a paper without one keeps the exact legacy draw.
 */
@Entity
@Table(name = "assessment_blueprints", uniqueConstraints =
        @UniqueConstraint(name = "uq_blueprint_assessment_version", columnNames = {"assessment_id", "version"}),
        indexes = @Index(name = "idx_blueprints_assessment_status", columnList = "assessment_id, status"))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentBlueprint {

    public enum Status { DRAFT, ACTIVE, ARCHIVED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "blueprint_id")
    private Long blueprintId;

    @Column(name = "assessment_id", nullable = false)
    private Long assessmentId;

    @Column(name = "version", nullable = false)
    private Integer version;

    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private Status status;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "created_by")
    private Integer createdBy;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "activated_at")
    private LocalDateTime activatedAt;
}
