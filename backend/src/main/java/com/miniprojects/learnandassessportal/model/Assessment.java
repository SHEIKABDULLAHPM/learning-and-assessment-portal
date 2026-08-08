package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "assessments")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Assessment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long assessmentId;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @ManyToOne
    @JoinColumn(name = "course_id", nullable = false)
    @JsonIgnoreProperties({"instructor"})
    private Course course;

    @ManyToOne
    @JoinColumn(name = "instructor_id", nullable = false)
    @JsonIgnoreProperties({"passwordHash", "accountStatus", "createdAt"})
    private User instructor;

    @Column(nullable = false)
    private LocalDateTime scheduledAt;

    @Column(nullable = false)
    private Integer durationMinutes;

    private String venue;

    @Column(nullable = false)
    private Integer totalSlots;

    @Column(nullable = false)
    private LocalDate slotStartDate;

    @Column(nullable = false)
    private LocalDate slotEndDate;

    @Column(nullable = false)
    @Builder.Default
    private Integer slotStartHour = 9;

    @Column(nullable = false)
    @Builder.Default
    private Integer slotEndHour = 18;

    @Column(nullable = false)
    @Builder.Default
    private Integer bookedSlots = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private AssessmentStatus status = AssessmentStatus.SCHEDULED;

    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @OneToMany(mappedBy = "assessment", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<AssessmentQuestion> questions = new ArrayList<>();

    @OneToOne(mappedBy = "assessment", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @JsonIgnoreProperties({"assessment"})
    private ProctoringPolicy proctoringPolicy;

    // ─── Result settings (instructor-controlled) ────────────────

    @Column(nullable = false)
    @Builder.Default
    private Integer passMarks = 100;

    @Column(nullable = true)
    private Integer attemptLimit;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private ResultVisibility resultVisibility = ResultVisibility.IMMEDIATE;

    @Column(nullable = false)
    @Builder.Default
    private Boolean showProctoringInfo = true;

    @Column(nullable = false)
    @Builder.Default
    private Boolean showDetailedResult = true;

    public enum AssessmentStatus {
        DRAFT, SCHEDULED, IN_PROGRESS, COMPLETED, CANCELLED
    }

    public enum ResultVisibility {
        IMMEDIATE, MANUAL
    }
}
