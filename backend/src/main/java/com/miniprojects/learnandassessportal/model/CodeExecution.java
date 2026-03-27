package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "code_executions")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CodeExecution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Integer userId;

    @Column(nullable = false)
    private String language;

    @Column(name = "source_code", columnDefinition = "LONGTEXT", nullable = false)
    private String sourceCode;

    @Column(columnDefinition = "TEXT")
    private String stdin;

    @Column(columnDefinition = "LONGTEXT")
    private String output;

    @Column(columnDefinition = "TEXT")
    private String error;

    @Column(name = "status_code")
    private int statusCode;

    @Column(name = "status_description")
    private String statusDescription;

    private String memory;

    @Column(name = "cpu_time")
    private String cpuTime;

    @Column(name = "executed_at")
    private LocalDateTime executedAt;
}
