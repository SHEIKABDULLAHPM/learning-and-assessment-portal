package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "Users")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer userId;

    @Column(nullable = false)
    private String fullName;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(unique = true)
    private String authId;

    // Per-user single-session epoch. Persisted so single-session enforcement is
    // consistent across multiple backend instances (in-memory tracking made a
    // token minted on one instance look "stale" on the other, randomly logging
    // students out under load balancing / failover).
    @Column
    @JsonIgnore
    private Long sessionEpoch;

    @Column(nullable = false)
    @JsonIgnore
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private AccountStatus accountStatus = AccountStatus.ACTIVE;

    @Column
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column
    private String phone;

    @Column(length = 500)
    private String bio;

    @Column
    private String department;

    @Column
    private String avatarUrl;

    @Column
    private String rollNumber;

    @Column
    private String employeeId;

    @Column
    private String program;

    // Quoted: `year` is a reserved word in H2 (and a keyword in MySQL); the
    // backtick keeps the H2 test context (create-drop) and MySQL validate happy.
    @Column(name = "`year`")
    private String year;

    @Column
    private String semester;

    @Column
    private String designation;

    @Column(nullable = false)
    @Builder.Default
    private Boolean emailNotifications = true;

    @Column(nullable = false)
    @Builder.Default
    private Boolean assessmentReminders = true;

    @Column(nullable = false)
    @Builder.Default
    private Boolean courseUpdates = false;

    public enum Role {
        ADMIN, INSTRUCTOR, STUDENT
    }

    public enum AccountStatus {
        ACTIVE, INACTIVE
    }
}
