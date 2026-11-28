package com.miniprojects.learnandassessportal.dto.obe;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Complete-set replacement payload for a question's learning-objective tags.
 * The submitted list becomes the question's full tag set, so omitting an
 * objective removes it. An empty list is valid and clears the tags.
 */
public record QuestionObjectiveSetRequest(
        @NotNull List<Long> objectiveIds
) {
}
