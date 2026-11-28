package com.miniprojects.learnandassessportal.dto.obe;

/**
 * Scalar view of a V095 {@code bloom_levels} seed row. No entity or relation is
 * exposed, so Jackson can never walk a lazy proxy.
 */
public record BloomLevelResponse(
        Long bloomId,
        Integer levelOrder,
        String code,
        String name,
        String description,
        Boolean active
) {
}
