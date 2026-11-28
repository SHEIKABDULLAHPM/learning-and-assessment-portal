package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * V095 {@code learning_objective_clo_mappings} row. Foreign keys are scalar IDs,
 * so a read can never trigger lazy proxy serialization. This mapping has no
 * weight or active flag in V095. Phase 2 is read-only support.
 */
@Entity
@Table(name = "learning_objective_clo_mappings", uniqueConstraints =
        @UniqueConstraint(name = "uq_objective_clo_mapping", columnNames = {"objective_id", "clo_id"}))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LearningObjectiveCloMapping {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "mapping_id")
    private Long mappingId;

    @Column(name = "objective_id", nullable = false)
    private Long objectiveId;

    @Column(name = "clo_id", nullable = false)
    private Long cloId;

    @Column(name = "created_at")
    private LocalDateTime createdAt;
}
