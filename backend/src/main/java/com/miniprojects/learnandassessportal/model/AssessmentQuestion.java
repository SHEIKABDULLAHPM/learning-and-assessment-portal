package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "assessment_questions")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long questionId;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Difficulty difficulty;

    @Column(columnDefinition = "TEXT")
    private String inputFormat;

    @Column(columnDefinition = "TEXT")
    private String outputFormat;

    @Column(columnDefinition = "TEXT")
    private String constraints;

    @Column(columnDefinition = "TEXT")
    private String sampleInput;

    @Column(columnDefinition = "TEXT")
    private String sampleOutput;

    @Column(columnDefinition = "TEXT")
    private String starterCode;

    @Column(columnDefinition = "TEXT")
    private String optionsJson;

    @Column
    @JsonIgnore
    private String correctAnswer;

    /** Name of the section this question belongs to (e.g. "Section 1", "MCQ Part A"). Kept for backward compat. */
    @Column(name = "section_name")
    private String sectionName;

    /** The assessment section this question belongs to. Nullable for legacy questions. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "section_id")
    @JsonIgnoreProperties({"assessment", "hibernateLazyInitializer", "handler"})
    private AssessmentSection section;

    /** True for "Multiple Answer" questions where several options can be correct. */
    @Column(name = "multiple_answer", nullable = false)
    @Builder.Default
    private Boolean multipleAnswer = false;

    /** Explicit question type: SINGLE_ANSWER, MULTIPLE_ANSWER, or FILL_BLANK. */
    @Enumerated(EnumType.STRING)
    @Column(name = "question_type", length = 30)
    private QuestionType questionType;

    /** Marks awarded for a correct answer (defaults to 1 per question). */
    @Column(nullable = false)
    @Builder.Default
    private Integer marks = 1;

    /**
     * Hidden per-question verification script for Linux (script) questions. A
     * bash script run inside the student's container that inspects the final
     * system state and prints structured {@code CHECK|id|PASS|FAIL|message}
     * lines. Never exposed to the student. When null, the question falls back
     * to the bundled default verifier (or the assessment's marked sheet).
     */
    @Column(name = "verification_script", columnDefinition = "LONGTEXT")
    @JsonIgnore
    private String verificationScript;


    @ManyToOne
    @JoinColumn(name = "assessment_id", nullable = false)
    @JsonIgnore
    private Assessment assessment;

    /**
     * Get the effective section name: prefer the linked section's title, fall back to the legacy string field.
     */
    @jakarta.persistence.Transient
    @JsonProperty("effectiveSectionName")
    public String getEffectiveSectionName() {
        if (section != null && section.getTitle() != null) {
            return section.getTitle();
        }
        return sectionName;
    }

    /**
     * The ID of the section this question belongs to.
     */
    @jakarta.persistence.Transient
    @JsonProperty("sectionId")
    public Long getSectionId() {
        return section != null ? section.getSectionId() : null;
    }

    @OneToMany(mappedBy = "question", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<AssessmentTestCase> testCases = new ArrayList<>();

    /**
     * The caller-student's own saved answer for this question, populated ONLY on the
     * student-facing question payload (my-questions) from their current attempt's
     * latest submission (saveMcqAnswer / saveScriptAnswer / submitCode). Lets a
     * resume on ANOTHER device restore answers that were already persisted
     * server-side (STU-018) instead of showing an empty paper. Not a persisted
     * column (JPA Transient), never populated on instructor/admin payloads, and
     * always scoped to the authenticated student's own attempt rows — the endpoint
     * enforces the slot window and course access for the caller.
     */
    @jakarta.persistence.Transient
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String studentAnswer;

    /**
     * The bucket the saved answer belongs to: {@code "mcq"} / {@code "script"}
     * (restored into the MCQ/script answer maps) or a Judge0 language id such as
     * {@code java} / {@code python3} for a code draft. Null whenever
     * {@link #studentAnswer} is null.
     */
    @jakarta.persistence.Transient
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String studentAnswerLanguage;

    public enum Difficulty {
        EASY, MEDIUM, HARD
    }

    public enum QuestionType {
        SINGLE_ANSWER, MULTIPLE_ANSWER, FILL_BLANK,
        TRUE_FALSE, SHORT_ANSWER, DESCRIPTIVE, SCENARIO_BASED
    }
}
