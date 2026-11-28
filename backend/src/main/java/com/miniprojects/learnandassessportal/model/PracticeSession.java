package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * A server-side practice session (STU-A10).
 *
 * <p>The practice arena used to be gated by {@code sessionStorage.practice_started} — a
 * browser flag. A flag is not state the server can see, so the code-execution endpoints
 * were reachable by any authenticated student who never "started" anything, and the
 * "session" vanished with a cleared tab. This row is that state: one open session per
 * student, opened explicitly, expired by the server, and ended by the student.</p>
 *
 * <p>It carries no scoring meaning — practice is ungraded. It exists so that
 * {@code run}/{@code submit} can require a real, recorded session and so a session has a
 * truthful start/end to report.</p>
 */
@Entity
@Table(name = "practice_sessions")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class PracticeSession {

    public enum Status {
        ACTIVE,
        ENDED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "session_id")
    private Long sessionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    @JsonIgnoreProperties({"hibernateLazyInitializer", "handler", "passwordHash", "authorities"})
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private Status status;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    /** Last code execution recorded against this session; null until the first run/submit. */
    @Column(name = "last_activity_at")
    private LocalDateTime lastActivityAt;

    @Column(name = "ended_at")
    private LocalDateTime endedAt;

    /** Why the session closed: STUDENT_EXIT, EXPIRED, or SUPERSEDED. */
    @Column(name = "end_reason", length = 40)
    private String endReason;
}
