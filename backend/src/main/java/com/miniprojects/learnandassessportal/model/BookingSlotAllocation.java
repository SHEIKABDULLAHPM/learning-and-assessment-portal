package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * Maps a BookingSlot to eligible VenueAllocations for internal capacity tracking.
 *
 * This entity is NOT visible to students. It's used by the backend to:
 * 1. Determine which venues are eligible for a time window
 * 2. Track capacity across eligible venues
 * 3. Allocate a specific venue at booking time
 *
 * The VenueAllocation entity represents a physical venue's capacity for a
 * specific course/level/assessment. This mapping connects student-facing
 * time windows to internal venue capacity.
 *
 * Example:
 * - BookingSlot (10:00-11:00) maps to:
 *   - VenueAllocation A (Venue A, capacity 500, priority 1)
 *   - VenueAllocation B (Venue B, capacity 200, priority 2)
 *   - VenueAllocation C (Venue C, capacity 100, priority 3)
 *
 * At booking time, the system selects the first eligible venue with capacity.
 */
@Entity
@Table(name = "booking_slot_allocations")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingSlotAllocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    /** The booking slot this allocation applies to. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "slot_id", nullable = false)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private BookingSlot slot;

    /** The venue allocation eligible for this slot. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "allocation_id", nullable = false)
    @JsonIgnoreProperties({"eligibilities", "schedules", "hibernateLazyInitializer", "handler"})
    private VenueAllocation allocation;

    /** The capacity of this venue allocation at the time this mapping was created. */
    @Column(name = "allocation_capacity", nullable = false)
    private Integer allocationCapacity;

    /** Priority of this venue allocation (lower = higher priority). */
    @Column(nullable = false)
    @Builder.Default
    private Integer priority = 0;

    /** When this mapping was created. */
    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();
}
