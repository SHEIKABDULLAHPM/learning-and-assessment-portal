package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.LocalDateTime;

@Entity
@Table(name = "assessment_slots", uniqueConstraints = {
        @UniqueConstraint(name = "uq_slot_student_window",
                columnNames = {"assessment_id", "slot_date", "slot_index", "student_id"})
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentSlot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long slotId;

    @ManyToOne
    @JoinColumn(name = "assessment_id", nullable = false)
    @JsonIgnoreProperties({"questions"})
    private Assessment assessment;

    @ManyToOne
    @JoinColumn(name = "student_id", nullable = false)
    @JsonIgnoreProperties({"passwordHash", "accountStatus", "createdAt"})
    private User student;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private SlotStatus status = SlotStatus.BOOKED;

    @Builder.Default
    private LocalDateTime bookedAt = LocalDateTime.now();

    @Column(name = "slot_date", nullable = false)
    private LocalDate slotDate;

    @Column(name = "slot_time", nullable = false)
    private LocalTime slotTime;

    @Column(name = "slot_index", nullable = false)
    private Integer slotIndex;

    @Transient
    private Long attemptCount;

    /**
     * Booking lifecycle. ACTIVE (consumes capacity): BOOKED/CONFIRMED (= HELD +
     * CONFIRMED collapsed for backward compat), CHECKED_IN (student arrived &
     * started), IN_PROGRESS (exam live). TERMINAL: COMPLETED (= CONSUMED), EXPIRED
     * (= NO_SHOW), CANCELLED, REJECTED. Legacy names COMPLETED/EXPIRED are kept so
     * every existing sweep/frontend match works unchanged; the spec names CONSUMED
     * and NO_SHOW map onto them.
     */
    public enum SlotStatus {
        BOOKED, CONFIRMED, CHECKED_IN, IN_PROGRESS, COMPLETED, EXPIRED, CANCELLED, REJECTED
    }
}
