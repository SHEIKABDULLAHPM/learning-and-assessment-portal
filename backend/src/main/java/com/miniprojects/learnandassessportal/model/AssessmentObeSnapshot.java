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
 * V096 {@code assessment_obe_snapshots} row: the immutable OBE picture frozen at
 * grading time (mirroring V090's grading snapshot). Stored as versioned JSON so a
 * later taxonomy/blueprint change can never rewrite a historical attainment.
 */
@Entity
@Table(name = "assessment_obe_snapshots", uniqueConstraints =
        @UniqueConstraint(name = "uq_obe_snapshot_attempt", columnNames = {"attempt_id"}),
        indexes = {
                @Index(name = "idx_obe_snapshots_assessment", columnList = "assessment_id"),
                @Index(name = "idx_obe_snapshots_result", columnList = "result_id")
        })
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentObeSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "snapshot_id")
    private Long snapshotId;

    @Column(name = "assessment_id", nullable = false)
    private Long assessmentId;

    @Column(name = "attempt_id")
    private Long attemptId;

    @Column(name = "result_id")
    private Long resultId;

    @Column(name = "blueprint_id")
    private Long blueprintId;

    @Column(name = "snapshot_version", nullable = false)
    private Integer snapshotVersion;

    @Column(name = "obe_json", columnDefinition = "LONGTEXT", nullable = false)
    private String obeJson;

    @Column(name = "captured_at")
    private LocalDateTime capturedAt;
}
