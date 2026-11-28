package com.miniprojects.learnandassessportal.dto;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * Student-facing booking time-window response.
 *
 * <p>Multiple eligible venues supporting the same window are aggregated into a single
 * entry, so {@code maxCapacity} is the aggregate across every venue that can serve the
 * window and {@code remainingCapacity} is what is left of that aggregate.
 *
 * <p><strong>Capacity IS exposed</strong> ({@code maxCapacity}, {@code bookedCount},
 * {@code remainingCapacity}) so a student can see whether a window still has room before
 * choosing it. Only aggregate counts are shown — never per-venue figures.
 *
 * <p><strong>Venue identity is deliberately NOT exposed here.</strong> The specific venue
 * and allocation are decided when the booking is actually made and are recorded on the
 * resulting {@code student_bookings} row ({@code allocated_venue_name},
 * {@code allocated_allocation_id}), so telling a student "Lab Block-2" before they have
 * booked would promise a room the booking engine may not actually assign.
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
    /** Assigned instructor / proctor */
    private Integer instructorId;
    private String instructorName;
    private String instructorEmail;
}
