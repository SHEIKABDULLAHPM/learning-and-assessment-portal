package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.service.ViolationLogPurgeService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Admin surface for truncating the proctoring violation log.
 *
 * <p>Separate from {@link EvidenceRetentionController} on purpose: the retention
 * sweep applies a POLICY (age windows, dry-run default, holds), while a purge is
 * an explicit, one-off operator action that removes log data outright.
 *
 * <p>Every route is under {@code /api/admin/**}, which {@code SecurityConfig}
 * restricts to ADMIN, and the class carries the same {@code @PreAuthorize} as
 * defence in depth.
 */
@RestController
@RequestMapping("/api/admin/violations")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class ViolationLogAdminController {

    private final ViolationLogPurgeService purgeService;

    /**
     * Truncates the violation log.
     *
     * <p>Body (all optional):
     * <ul>
     *   <li>{@code assessmentId} — limit the purge to one assessment</li>
     *   <li>{@code includeLive} — also purge rows of live / held sessions</li>
     *   <li>{@code resetCounters} — also zero the durable per-session counters</li>
     *   <li>{@code dryRun} — report what would change and change nothing</li>
     * </ul>
     */
    @PostMapping("/purge")
    public ResponseEntity<Map<String, Object>> purge(
            @RequestBody(required = false) Map<String, Object> body,
            @AuthenticationPrincipal UserDetails principal) {
        Map<String, Object> request = body == null ? Map.of() : body;

        Long assessmentId = null;
        Object rawAssessmentId = request.get("assessmentId");
        if (rawAssessmentId != null && !String.valueOf(rawAssessmentId).isBlank()) {
            try {
                assessmentId = Long.valueOf(String.valueOf(rawAssessmentId));
            } catch (NumberFormatException ex) {
                return ResponseEntity.badRequest()
                        .body(Map.of("message", "assessmentId must be a number"));
            }
        }

        boolean includeLive = Boolean.TRUE.equals(request.get("includeLive"));
        boolean resetCounters = Boolean.TRUE.equals(request.get("resetCounters"));
        boolean dryRun = Boolean.TRUE.equals(request.get("dryRun"));

        ViolationLogPurgeService.PurgeSummary summary = purgeService.purge(
                assessmentId, includeLive, resetCounters, dryRun,
                principal == null ? "unknown" : principal.getUsername());

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("mode", summary.mode());
        response.put("totalRows", summary.totalRows());
        response.put("protectedRows", summary.protectedRows());
        response.put("deleted", summary.deleted());
        response.put("countersReset", summary.countersReset());
        response.put("partialWork", summary.partialWork());
        response.put("message", summary.message());
        return ResponseEntity.ok(response);
    }
}
