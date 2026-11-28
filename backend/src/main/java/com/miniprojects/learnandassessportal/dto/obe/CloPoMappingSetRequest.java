package com.miniprojects.learnandassessportal.dto.obe;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Complete-set replacement payload for a CLO's PO mappings. The list replaces
 * every existing mapping for that CLO, so omitting a PO removes it. An empty
 * list is valid and clears the mappings.
 */
public record CloPoMappingSetRequest(
        @NotNull List<@Valid CloPoMappingEntry> mappings
) {
}
