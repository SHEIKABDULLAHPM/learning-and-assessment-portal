package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Primary student-facing booking entity: a time window.
 *
 * A BookingSlot represents when a student can book, independent of which
 * specific venue will be used. The slot carries the aggregated capacity
 * across all eligible venues, and the actual venue allocation happens at
 * booking time via the BookingEngine.
 *
 * Key design decisions:
 * - One BookingSlot per unique time window (start + end + duration)
 * - Capacity is computed from eligible venue allocations, not a snapshot
 * - Eligibility (course/level/assessment) is stored in BookingSlotEligibility
 * - Venue allocation is determined at booking time, not at slot generation
 *
 * Flow: Admin creates schedule → Slot Generation → One slot per window →
 *       Student sees unique time window → Books → Backend allocates venue
 */
@Entity
@Table(name = "booking_slots")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingSlot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "slot_id")
    private Long slotId;

    /** Start date/time of this booking window (authoritative business time). */
    @Column(name = "start_datetime", nullable = false)
    private LocalDateTime startDateTime;

    /** End date/time of this booking window. Always computed server-side: startDateTime + durationMinutes. */
    @Column(name = "end_datetime", nullable = false)
    private LocalDateTime endDateTime;

    /** Duration of this booking window in minutes. Separate from assessment duration. */
    @Column(name = "duration_minutes", nullable = false)
    private Integer durationMinutes;

    /** Maximum number of students that can book this time window (sum of eligible venue capacities minus existing allocations). */
    @Column(name = "max_capacity", nullable = false)
    private Integer maxCapacity;

    /** Number of bookings so far; incremented transactionally at booking time. */
    @Column(name = "booked_count", nullable = false)
    @Builder.Default
    private Integer bookedCount = 0;

    /** When booking opens for this slot (authoritative business time). */
    @Column(name = "opens_at", nullable = false)
    private LocalDateTime opensAt;

    /** When booking closes for this slot. If null, booking closes at slot end. */
    @Column(name = "closes_at")
    private LocalDateTime closesAt;

    /** Current status of this slot. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private SlotStatus status = SlotStatus.ACTIVE;

    /** When this slot was created. */
    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    /** When this slot was last updated. */
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /** Assigned instructor / proctor for this slot. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "instructor_id")
    private User instructor;

    /** Eligible courses/levels/assessments for this slot. */
    @OneToMany(mappedBy = "slot", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    private List<BookingSlotEligibility> eligibilities = new ArrayList<>();

    /** Venue allocations eligible for this slot. */
    @OneToMany(mappedBy = "slot", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    private List<BookingSlotAllocation> venueAllocations = new ArrayList<>();

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public enum SlotStatus {
        ACTIVE, CLOSED, EXPIRED, ARCHIVED
    }

    /**
     * Compute remaining capacity for this slot.
     * maxCapacity is the sum of eligible venue capacities.
     * bookedCount tracks how many students have booked.
     */
    public int getRemainingCapacity() {
        int cap = maxCapacity != null ? maxCapacity : 0;
        int booked = bookedCount != null ? bookedCount : 0;
        return Math.max(0, cap - booked);
    }

    /**
     * Check if this slot is still bookable at the given time.
     */
    public boolean isBookable(LocalDateTime now) {
        int cap = maxCapacity != null ? maxCapacity : 0;
        int booked = bookedCount != null ? bookedCount : 0;
        if (status != SlotStatus.ACTIVE || booked >= cap) {
            return false;
        }
        if (now != null) {
            if (startDateTime != null && !startDateTime.isAfter(now)) {
                return false;
            }
            if (endDateTime != null && !endDateTime.isAfter(now)) {
                return false;
            }
            if (closesAt != null && !closesAt.isAfter(now)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Check if this slot is still bookable right now.
     */
    public boolean isBookable() {
        return isBookable(LocalDateTime.now());
    }
}
