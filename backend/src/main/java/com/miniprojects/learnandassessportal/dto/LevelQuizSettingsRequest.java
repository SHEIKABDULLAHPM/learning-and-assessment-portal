package com.miniprojects.learnandassessportal.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Body of {@code PUT /api/instructor/levels/{levelId}/quiz/{quizId}}.
 *
 * <p>Every field is optional and applied only when non-null, which is the documented
 * partial-update contract of {@code QuizService#updateLevelQuizSettings}.</p>
 *
 * <p>This exists so a malformed body is rejected by Jackson with a 400 before any service
 * code runs. The previous {@code Map<String, Object>} body read numbers with an unchecked
 * {@code ((Number) body.get(...))} cast, so a client sending {@code "questionsPerAttempt":
 * "abc"} (or any non-numeric JSON value) hit a {@link ClassCastException} and surfaced as a
 * 500 "Unexpected server error" instead of a validation failure.</p>
 */
@Data
@NoArgsConstructor
public class LevelQuizSettingsRequest {
    private String title;
    private String description;
    private Integer questionsPerAttempt;
    private Integer durationMinutes;
    private Boolean published;
    private Integer marksPerQuestion;
    private Double passingPercentage;
}
