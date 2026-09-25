package com.miniprojects.learnandassessportal.dto;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * Student-facing booking time-window response.
 * Multiple eligible venues supporting the same window are aggregated into
 * a single entry. No venue, capacity, or seat information is exposed.
 */
@Data
public class BookingSlotResponse {
    private Long slotId;
    private LocalDateTime startDateTime;
    private LocalDateTime endDateTime;
    private Integer durationMinutes;
    private String date;      // e.g. "2026-09-02"
    private String startTime; // e.g. "09:00"
    private String endTime;   // e.g. "10:00"
    private String status;    // "AVAILABLE"
    private String label;     // e.g. "09:00 AM – 10:00 AM"
    private Integer maxCapacity;
    private Integer bookedCount;
    private Integer remainingCapacity;
    /** Booking Availability: when students may start booking this window. */
    private LocalDateTime opensAt;
    /** Booking window expiry: null = open until the slot ends. */
    private LocalDateTime closesAt;
}
