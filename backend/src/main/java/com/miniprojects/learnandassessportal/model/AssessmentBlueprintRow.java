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

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * V096 {@code assessment_blueprint_rows} target row. A row is one dimension bucket
 * (for example {@code DIFFICULTY}/{@code EASY} or {@code BLOOM}/{@code APPLY}) with
 * a target count/percentage and optional min/max bounds.
 */
@Entity
@Table(name = "assessment_blueprint_rows", uniqueConstraints =
        @UniqueConstraint(name = "uq_blueprint_row_dimension", columnNames = {"blueprint_id", "dimension", "ref_key"}),
        indexes = @Index(name = "idx_blueprint_rows_blueprint", columnList = "blueprint_id"))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentBlueprintRow {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "row_id")
    private Long rowId;

    @Column(name = "blueprint_id", nullable = false)
    private Long blueprintId;

    @Column(name = "dimension", nullable = false, length = 20)
    private String dimension;

    @Column(name = "ref_id")
    private Long refId;

    @Column(name = "ref_key", nullable = false, length = 120)
    private String refKey;

    @Column(name = "label", length = 255)
    private String label;

    @Column(name = "target_count")
    private Integer targetCount;

    @Column(name = "target_percentage", precision = 5, scale = 2)
    private BigDecimal targetPercentage;

    @Column(name = "target_marks")
    private Double targetMarks;

    @Column(name = "min_count")
    private Integer minCount;

    @Column(name = "max_count")
    private Integer maxCount;

    @Column(name = "display_order", nullable = false)
    private Integer displayOrder;

    @Column(name = "created_at")
    private LocalDateTime createdAt;
}
