package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Entity
@Table(name = "assessment_slots", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"assessment_id", "slot_date", "slot_index"})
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

    public enum SlotStatus {
        BOOKED, CONFIRMED, IN_PROGRESS, COMPLETED, CANCELLED
    }
}
