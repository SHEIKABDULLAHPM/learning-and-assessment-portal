package com.miniprojects.learnandassessportal.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentSectionRequest {
    private String title;
    private String description;
    private Long categoryId;
    private Long typeId;
    private Integer displayOrder;
    private String navigationMode; // FREE or SEQUENTIAL
    private Boolean enabled;

    // ---------------------------------------------------------------------
    // Per-section settings. A multi-section assessment is ONE assessment with
    // MULTIPLE INDEPENDENTLY CONFIGURED SECTIONS.
    //
    // On UPDATE these nine fields are applied as a COMPLETE settings payload:
    // an explicit null means "inherit the assessment-level setting" (clear this
    // section's override). Structural fields above keep their existing
    // null-means-no-change partial-update behavior.
    //
    // The payload is required to be all-or-nothing. Previously a body carrying
    // only SOME of these keys silently nulled every one of them, so a partial
    // update (or an empty {}) destroyed a section's whole scoring configuration.
    // The setters below record WHICH keys the client actually sent, letting the
    // service tell "absent" from "explicitly null" and reject a partial scoring
    // payload with 400 instead of wiping it. The Instructor UI always sends the
    // complete form, so resetting a field to Inherit still works.
    // ---------------------------------------------------------------------

    /** Max marks for THIS section. Null = inherit/derive from its questions' marks. */
    private Double maxMarks;

    /** Negative-marking percentage for THIS section. Null = inherit the assessment's value. */
    private Double negativeMarking;

    /** Instructor-configured marks per question for THIS section. Null = inherit each question's own marks. */
    private Integer marksPerQuestion;

    /** How many questions THIS section contributes per attempt. Null = inherit the assessment's question_count. */
    private Integer questionsPerAttempt;

    /** Time limit for THIS section in minutes. Null = no section-specific limit. */
    private Integer timeLimitMinutes;

    /** Passing criteria (marks) for THIS section. Null = inherit the assessment's pass_marks. */
    private Double passMarks;

    /** Randomize question selection/order for THIS section. Null = inherit the proctoring policy. */
    private Boolean questionRandomizationEnabled;

    /** Optional window from which THIS section becomes available. */
    private LocalDateTime availableFrom;

    /** Optional window after which THIS section is no longer available. */
    private LocalDateTime availableTo;

    /**
     * Names of the per-section settings keys actually present in the request body.
     * Jackson invokes a setter for every key that is present — including one whose
     * value is explicitly {@code null} — and never for an absent key, which is exactly
     * the distinction this needs.
     */
    @JsonIgnore
    private final Set<String> providedSettings = new LinkedHashSet<>();

    @JsonIgnore
    public Set<String> getProvidedSettings() {
        return Collections.unmodifiableSet(providedSettings);
    }

    public void setMaxMarks(Double v) { this.maxMarks = v; providedSettings.add("maxMarks"); }
    public void setNegativeMarking(Double v) { this.negativeMarking = v; providedSettings.add("negativeMarking"); }
    public void setMarksPerQuestion(Integer v) { this.marksPerQuestion = v; providedSettings.add("marksPerQuestion"); }
    public void setQuestionsPerAttempt(Integer v) { this.questionsPerAttempt = v; providedSettings.add("questionsPerAttempt"); }
    public void setTimeLimitMinutes(Integer v) { this.timeLimitMinutes = v; providedSettings.add("timeLimitMinutes"); }
    public void setPassMarks(Double v) { this.passMarks = v; providedSettings.add("passMarks"); }
    public void setQuestionRandomizationEnabled(Boolean v) { this.questionRandomizationEnabled = v; providedSettings.add("questionRandomizationEnabled"); }
    public void setAvailableFrom(LocalDateTime v) { this.availableFrom = v; providedSettings.add("availableFrom"); }
    public void setAvailableTo(LocalDateTime v) { this.availableTo = v; providedSettings.add("availableTo"); }
}
