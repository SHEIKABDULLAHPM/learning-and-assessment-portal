package com.miniprojects.learnandassessportal.dto.obe;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Create/update payload for a blueprint draft. The {@code rows} list is a
 * complete replacement of the draft's target rows.
 */
public record BlueprintSaveRequest(
        @Size(max = 4000) String notes,
        @NotNull List<@Valid BlueprintRowRequest> rows
) {
}
