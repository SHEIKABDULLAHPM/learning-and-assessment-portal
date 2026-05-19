package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "proctoring_action_approvals")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProctoringActionApproval {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String sessionId;

    @Column(nullable = false)
    private Long assessmentId;

    @Column(nullable = false)
    private String actionType;

    @Column(nullable = false)
    private String requestedBy;

    private String approvedBy;

    @Column(nullable = false)
    private String status;

    @Column(columnDefinition = "TEXT")
    private String justification;

    @Column(nullable = false)
    private LocalDateTime requestedAt;

    private LocalDateTime approvedAt;
}
