package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "refresh_tokens")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "token", nullable = false, unique = true, length = 128)
    @JsonIgnore
    private String tokenHash;

    @Column(name = "token_hash", length = 128)
    @JsonIgnore
    private String legacyTokenHash;

    @Column(nullable = false)
    private LocalDateTime issuedAt;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    private LocalDateTime revokedAt;

    @Column(nullable = false)
    private boolean revoked;

    private String ipAddress;

    @Column(length = 512)
    private String userAgent;

    @PrePersist
    private void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (legacyTokenHash == null || legacyTokenHash.isBlank()) {
            legacyTokenHash = tokenHash;
        }
        if (issuedAt == null) {
            issuedAt = now;
        }
        if (createdAt == null) {
            createdAt = issuedAt != null ? issuedAt : now;
        }
        // Ensure non-null value for databases that require explicit boolean on insert
        if (!revoked) {
            revoked = false;
        }
    }
}
