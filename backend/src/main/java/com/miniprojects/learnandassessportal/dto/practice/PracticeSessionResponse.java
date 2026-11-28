package com.miniprojects.learnandassessportal.dto.practice;

import java.time.LocalDateTime;

/**
 * Server-side practice-session state (STU-A10).
 *
 * <p>Deliberately tiny and free of any {@code User} reference: the recipient is derived
 * from the JWT, so this payload can never leak another account's identity.</p>
 */
public record PracticeSessionResponse(
        Long sessionId,
        String status,
        LocalDateTime startedAt,
        LocalDateTime lastActivityAt,
        /** When the server will consider this session over, even if never ended. */
        LocalDateTime expiresAt) {
}
