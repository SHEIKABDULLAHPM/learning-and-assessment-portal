package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * One in-app notification addressed to a single user (STU-A09).
 *
 * <p>This is deliberately a lean, append-only inbox and not an email pipeline: the
 * account already carries per-topic email preferences, but nothing in the product ever
 * told a student that their result had been published or that an instructor had replied
 * to their code review. A row here is the durable record of that event, and
 * {@code read_at} is the only mutable field.</p>
 *
 * <p>Rows cascade with the user, so deleting an account cannot leave notifications
 * pointing at a nonexistent recipient.</p>
 */
@Entity
@Table(name = "notifications", indexes = {
    @Index(name = "idx_notifications_user", columnList = "user_id"),
    @Index(name = "idx_notifications_unread", columnList = "user_id, read_at"),
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties({ "hibernateLazyInitializer", "handler" })
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long notificationId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    @JsonIgnoreProperties({ "passwordHash", "accountStatus", "createdAt" })
    private User user;

    /** Short machine-readable kind, e.g. RESULT_PUBLISHED or CODE_REVIEW_REPLY. */
    @Column(name = "type", nullable = false, length = 40)
    private String type;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "message", nullable = false, length = 1000)
    private String message;

    /** In-app route the student should open; null when the event has no page. */
    @Column(name = "link", length = 500)
    private String link;

    /** Null until the user has read it — the unread counter keys on this. */
    @Column(name = "read_at")
    private LocalDateTime readAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
