package com.miniprojects.learnandassessportal.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import org.hibernate.annotations.NotFound;
import org.hibernate.annotations.NotFoundAction;
import lombok.*;
import java.util.Arrays;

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
    @NotFound(action = NotFoundAction.IGNORE)
    private Course course;

    // EAGER (default ManyToOne): a level is a small reference row read together with
    // the assessment. EAGER keeps the level serializable in responses AND available to
    // the @Async auto-submit/finish paths that run off the servlet thread where
    // open-session-in-view does not apply (mirrors category/type below).
    @ManyToOne
    @JoinColumn(name = "level_id")
    @JsonIgnoreProperties({"course"})
    private CourseLevel level;

    @ManyToOne
    @JoinColumn(name = "instructor_id", nullable = false)
    @JsonIgnoreProperties({"passwordHash", "accountStatus", "createdAt"})
    private User instructor;

    // EAGER (default ManyToOne): category/type are tiny reference rows and are read
    // by determineAssessmentKind during finish/auto-submit. The @Async auto-submit
    // path runs off the servlet thread where open-session-in-view does not apply, so
    // LAZY here surfaced LazyInitializationException and silently dropped every
    // inactivity-timeout result ("Async auto-submit failed ... no session").
    @ManyToOne
    @JoinColumn(name = "category_id")
    @JsonIgnoreProperties({"types"})
    private AssessmentCategory category;

    @ManyToOne
    @JoinColumn(name = "type_id")
    @JsonIgnoreProperties({"category"})
    private AssessmentType type;

    @Column(columnDefinition = "TEXT")
    private String allowedCompilers;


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

    /**
     * Per-window booking capacity (nullable). When NULL, each booking window uses
     * the legacy global {@link #totalSlots} as its capacity. When set (> 0), every
     * individual time window is capped at this value — e.g. 30 seats at 10:00 and
     * 30 at 11:00 independently.
     */
    @Column(name = "capacity_per_slot")
    private Integer capacityPerSlot;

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

    /**
     * % of a question's marks deducted for a WRONG MCQ answer (0 = no negative
     * marking). Applied at finish time in scoreLatestSubmissions.
     */
    @Column(name = "negative_marking", nullable = false)
    @Builder.Default
    private Double negativeMarking = 0.0;

    /**
     * Number of questions randomly drawn per student from the question bank when
     * the exam is opened. NULL = present every question (MCQ/Linux) or the legacy
     * 1-EASY + 1-MEDIUM draw (coding).
     */
    @Column(name = "question_count", nullable = true)
    private Integer questionCount;

    /**
     * Instructor-configured default marks per question for MCQ/Linux assessments.
     * NULL means each question's own marks field is used.
     */
    @Column(name = "marks_per_question")
    private Integer marksPerQuestion;

    /**
     * Instructor-configured partial-credit marks awarded for a PARTIAL Linux task
     * result. NULL means no partial credit (0 marks for anything less than PASSED).
     */
    @Column(name = "partial_credit")
    private Integer partialCredit;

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

    /**
     * The marking script (bash) evaluated against the student's container state when a
     * Linux assessment is finished. Blank/null means the bundled default marked sheet
     * is used. Stored per-assessment so each Linux assessment can carry its own checks.
     */
    @Column(columnDefinition = "TEXT")
    @JsonIgnore
    private String linuxMarkedSheet;

    /**
     * Strict compiler check used at submit time: "mcq" always allowed (MCQ assessments
     * have no compiler), otherwise the compiler must be in the allowed list (or list empty = all).
     */
    public boolean isCompilerAllowedStrict(String compiler) {
        if (compiler == null || compiler.isBlank()) {
            return false;
        }
        if ("mcq".equalsIgnoreCase(compiler.trim())) {
            return true;
        }
        List<String> allowed = getAllowedCompilerList();
        return allowed.isEmpty() || allowed.contains(compiler.toLowerCase().trim());
    }

    /**
     * Parse the allowed compilers CSV into a normalized lowercase list.
     */
    public List<String> getAllowedCompilerList() {
        if (this.allowedCompilers == null || this.allowedCompilers.isBlank()) {
            return List.of();
        }
        return Arrays.stream(this.allowedCompilers.split(","))
                .map(String::trim)
                .map(String::toLowerCase)
                .toList();
    }

    /**
     * Production lifecycle. TRANSIENT states: DRAFT (incomplete) and VALIDATED
     * (configured but not yet announced). ACTIVE states: PUBLISHED (announced),
     * SCHEDULED (bookable/startable — the legacy gate kept for compatibility) and
     * OPEN (exam window currently live). TERMINAL: CLOSED (windows all ended) and
     * ARCHIVED (finished, retained for history). IN_PROGRESS and COMPLETED/CANCELLED
     * are legacy values kept so historical rows still parse; they are treated as an
     * active/terminal state respectively by {@link #isOpenForBooking()}.
     */
    public enum AssessmentStatus {
        DRAFT, VALIDATED, PUBLISHED, SCHEDULED, OPEN, CLOSED, ARCHIVED,
        IN_PROGRESS, COMPLETED, CANCELLED
    }

    /**
     * True when students may still book/start the assessment. SCHEDULED is the
     * legacy "live" value every existing gate checks; OPEN and PUBLISHED are the
     * newer production equivalents; legacy IN_PROGRESS stays bookable so historical
     * live rows keep working until the sweep closes them.
     */
    public boolean isOpenForBooking() {
        if (status == null) return false;
        switch (status) {
            case PUBLISHED:
            case SCHEDULED:
            case OPEN:
            case IN_PROGRESS:
                return true;
            default:
                return false;
        }
    }

    public enum ResultVisibility {
        IMMEDIATE, MANUAL
    }
}
