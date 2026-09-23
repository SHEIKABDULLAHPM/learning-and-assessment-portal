package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Entity
@Table(name = "allocation_schedules")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AllocationSchedule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long scheduleId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "allocation_id", nullable = false)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private VenueAllocation allocation;

    @Column(name = "slot_duration_minutes", nullable = false)
    private Integer slotDurationMinutes;

    /** Break/interval (minutes) between the end of one slot and the start of the next. Defaults to 0 (back-to-back). */
    @Column(name = "slot_interval_minutes", nullable = false)
    @Builder.Default
    private Integer slotIntervalMinutes = 0;

    @Column(name = "daily_start_time", nullable = false)
    private LocalTime dailyStartTime;

    @Column(name = "daily_end_time", nullable = false)
    private LocalTime dailyEndTime;

    /** Optional date range. A schedule WITHOUT a date range is a recurring
     *  "template": it drives bulk generation only for explicitly selected dates
     *  and never participates in automatic generation. */
    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "booking_opens_at", nullable = false)
    private LocalDateTime bookingOpensAt;

    @Column(nullable = false)
    @Builder.Default
    private Boolean enabled = true;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    /** Number of booking slots generated from this schedule (transient, set by the service). */
    @jakarta.persistence.Transient
    private Integer slotCount;
}
