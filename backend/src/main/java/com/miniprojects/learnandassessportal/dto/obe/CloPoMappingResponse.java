package com.miniprojects.learnandassessportal.dto.obe;

import java.math.BigDecimal;

/**
 * Scalar view of a V095 {@code clo_po_mappings} row. Both endpoints are scalar
 * IDs; no CLO/PO entity or relation is exposed to Jackson.
 */
public record CloPoMappingResponse(
        Long mappingId,
        Long cloId,
        Long poId,
        BigDecimal weight
) {
}
