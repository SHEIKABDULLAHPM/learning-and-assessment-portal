package com.miniprojects.learnandassessportal.dto.obe;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Complete-set replacement payload for a learning objective's CLO mappings. An
 * empty list is valid and clears the mappings.
 */
public record ObjectiveCloMappingSetRequest(
        @NotNull List<@NotNull Long> cloIds
) {
}
