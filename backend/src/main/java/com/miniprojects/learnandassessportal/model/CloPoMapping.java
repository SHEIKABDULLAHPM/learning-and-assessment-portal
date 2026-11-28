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

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * V095 {@code clo_po_mappings} row. Foreign keys are scalar IDs, so a read can
 * never trigger lazy proxy serialization. Phase 2 is read-only support.
 */
@Entity
@Table(name = "clo_po_mappings", uniqueConstraints =
        @UniqueConstraint(name = "uq_clo_po_mapping", columnNames = {"clo_id", "po_id"}))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CloPoMapping {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "mapping_id")
    private Long mappingId;

    @Column(name = "clo_id", nullable = false)
    private Long cloId;

    @Column(name = "po_id", nullable = false)
    private Long poId;

    @Column(name = "weight", precision = 5, scale = 2)
    private BigDecimal weight;

    @Column(name = "created_at")
    private LocalDateTime createdAt;
}
