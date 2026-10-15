package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * Maps a BookingSlot to eligible courses/levels/assessments.
 *
 * This replaces the allocation-based eligibility (AllocationEligibility) for
 * student-facing queries. A BookingSlot can be eligible for multiple
 * courses, levels, and assessments.
 *
 * Example:
 * - BookingSlot (10:00-11:00) eligible for:
 *   - Course A, Level 1, Assessment 1
 *   - Course A, Level 1, Assessment 2
 *   - Course B, Level 1, Assessment 1
 *
 * The eligibility determines which students can see and book this slot.
 */
@Entity

@Table(name = "booking_slot_eligibilities")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingSlotEligibility {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "eligibility_id")
    private Long eligibilityId;

    /** The booking slot this eligibility applies to. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "slot_id", nullable = false)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private BookingSlot slot;

    /** Course this slot is eligible for. If null, eligible for all courses. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id")
    @JsonIgnoreProperties({"instructor", "hibernateLazyInitializer", "handler"})
    private Course course;

    /** Level this slot is eligible for. If null, eligible for all levels. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "level_id")
    @JsonIgnoreProperties({"course", "hibernateLazyInitializer", "handler"})
    private CourseLevel level;

    /** Assessment this slot is eligible for. If null, eligible for all assessments. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assessment_id")
    @JsonIgnoreProperties({"questions", "hibernateLazyInitializer", "handler"})
    private Assessment assessment;

    /** When this eligibility was created. */
    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();
}
