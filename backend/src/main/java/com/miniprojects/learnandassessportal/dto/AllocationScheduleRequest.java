package com.miniprojects.learnandassessportal.dto;

import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Data
public class AllocationScheduleRequest {
    /** Slot duration in minutes (30, 60, 90, etc.). */
    private Integer slotDurationMinutes;

    /** Break/interval in minutes between the end of one slot and the start of the next (default 0). */
    private Integer slotIntervalMinutes;

    /** Earliest time a slot can start each day. */
    private LocalTime dailyStartTime;

    /** Latest time a slot can end each day. */
    private LocalTime dailyEndTime;

    /** First date for slot generation (inclusive). */
    private LocalDate startDate;

    /** Last date for slot generation (inclusive). */
    private LocalDate endDate;

    /** When slots from this schedule become visible and bookable. */
    private LocalDateTime bookingOpensAt;

    private Boolean enabled;
}
