package com.miniprojects.learnandassessportal.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Bulk attendance marking from the instructor's roll-call sheet.
 *
 * <p>Accepts a list so a whole lab can be marked in one request, which matters when a
 * demonstrator walks a row of forty seats. Every entry is still validated independently
 * against the assessment's own bookings, so a tampered {@code bookingId} belonging to a
 * different assessment is rejected rather than silently marked.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MarkAttendanceRequest {

    @NotNull(message = "entries is required")
    private List<Entry> entries;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Entry {
        @NotNull(message = "bookingId is required")
        private Long bookingId;

        @NotNull(message = "status is required")
        private String status;
    }
}