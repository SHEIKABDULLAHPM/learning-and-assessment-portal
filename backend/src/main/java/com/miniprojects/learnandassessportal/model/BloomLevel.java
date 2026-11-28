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
 * V095 {@code bloom_levels} seed row. Phase 2 read support only; no endpoint or
 * UI consumer is added. The six taxonomy rows are seeded by the migration and
 * schema guard.
 */
@Entity
@Table(name = "bloom_levels", uniqueConstraints = {
        @UniqueConstraint(name = "uq_bloom_levels_code", columnNames = "code"),
        @UniqueConstraint(name = "uq_bloom_levels_order", columnNames = "level_order")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BloomLevel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "bloom_id")
    private Long bloomId;

    @Column(name = "level_order", nullable = false)
    private Integer levelOrder;

    @Column(name = "code", nullable = false, length = 50)
    private String code;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "active", nullable = false)
    private Boolean active;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
