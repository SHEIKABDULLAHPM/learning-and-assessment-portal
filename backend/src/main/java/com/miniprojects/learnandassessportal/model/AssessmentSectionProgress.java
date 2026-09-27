package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Per-section clock for a single assessment attempt.
 *
 * <p>Exists so {@link AssessmentSection#getTimeLimitMinutes()} is enforced rather than
 * merely stored. Time is accrued from the server clock: whenever the student enters,
 * heartbeats inside, or leaves a section, the interval since {@code lastEnteredAt} is
 * added to {@code timeSpentSeconds}. Nothing here is derived from a client-supplied
 * duration, so the limit cannot be bypassed by editing browser state.</p>
 *
 * <p>Contract:</p>
 * <ul>
 *   <li>{@code timeSpentSeconds} accumulates across every visit to the section.</li>
 *   <li>{@code lastEnteredAt != null} means the student is inside the section right
 *       now (the clock is running); {@code null} means paused, so time spent outside
 *       the section is never charged to it.</li>
 *   <li>{@code timeLimitExpired} is sticky — once the budget is spent the section
 *       stays closed for the rest of the attempt.</li>
 *   <li>{@code completed} comes from the section's answers, never from the clock, so
 *       a student can always finish early.</li>
 * </ul>
 */
@Entity
@Table(name = "assessment_section_progress", uniqueConstraints = {
    @UniqueConstraint(name = "uq_section_progress_attempt_section", columnNames = {"attempt_id", "section_id"})
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentSectionProgress {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long progressId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "attempt_id", nullable = false)
    @JsonIgnoreProperties({"assessment", "student", "attempt", "sections", "proctoringPolicy", "instructor"})
    private AssessmentAttempt attempt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "section_id", nullable = false)
    @JsonIgnoreProperties({"questions", "assessment", "sections", "proctoringPolicy", "instructor"})
    private AssessmentSection section;

    /** Accumulated seconds across all visits; the clock never runs backwards. */
    @Column(name = "time_spent_seconds", nullable = false)
    private Integer timeSpentSeconds;

    /** Sticky: true once the section's time budget has been fully spent. */
    @Column(name = "time_limit_expired", nullable = false)
    private Boolean timeLimitExpired;

    @Column(nullable = false)
    private Boolean completed;

    /** Non-null while the student is inside the section (clock running). */
    @Column(name = "last_entered_at")
    private LocalDateTime lastEnteredAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
