package com.miniprojects.learnandassessportal.dto.obe;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/**
 * One CLO-to-PO mapping inside a complete-set replacement request.
 *
 * <p>{@code weight} is optional (V095 allows NULL) and, when supplied, is a
 * percentage in {@code [0, 100]}.</p>
 */
public record CloPoMappingEntry(
        @NotNull Long poId,
        @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal weight
) {
}
