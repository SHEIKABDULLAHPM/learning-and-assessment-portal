package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "audit_events")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String actorEmail;

    private String actorRole;

    private String targetType;

    private String targetId;

    @Column(nullable = false)
    private String action;

    @Column(columnDefinition = "TEXT")
    @JsonIgnore
    private String beforeState;

    @Column(columnDefinition = "TEXT")
    @JsonIgnore
    private String afterState;

    @Column(nullable = false)
    private LocalDateTime occurredAt;

    private String ipAddress;

    private String userAgent;

    @Column(columnDefinition = "TEXT")
    private String justification;
}
