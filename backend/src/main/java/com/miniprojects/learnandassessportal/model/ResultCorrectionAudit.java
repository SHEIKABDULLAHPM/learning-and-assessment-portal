package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "result_correction_audits", indexes = {
        @Index(name = "idx_rca_result", columnList = "result_id")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResultCorrectionAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "correction_id")
    private Long correctionId;

    @Column(name = "result_id", nullable = false)
    private Long resultId;

    @Column(name = "actor_id")
    private Integer actorId;

    @Column(name = "reason", columnDefinition = "TEXT", nullable = false)
    private String reason;

    @Column(name = "previous_value", nullable = false, length = 255)
    private String previousValue;

    @Column(name = "updated_value", nullable = false, length = 255)
    private String updatedValue;

    @Column(name = "created_at")
    private LocalDateTime createdAt;
}

