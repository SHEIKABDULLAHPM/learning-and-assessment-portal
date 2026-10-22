package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.EvidenceCleanupRunSummary;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.service.AuditLogService;
import com.miniprojects.learnandassessportal.service.EvidenceRetentionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Admin surface for the proctoring evidence-retention policy.
 *
 * <p>Deliberately its own controller: {@link com.miniprojects.learnandassessportal.controller.AdminController}
 * is class-level {@code @Transactional}, and a cleanup run must NOT be dragged into one big
 * transaction - it commits in bounded batches on purpose.</p>
 *
 * <p>All routes fall under {@code /api/admin/**}, which {@code SecurityConfig} restricts to
 * ADMIN (see the class-level {@link PreAuthorize} here as defence in depth).</p>
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class EvidenceRetentionController {

    private final EvidenceRetentionService evidenceRetentionService;
    private final ProctoringSessionRepository proctoringSessionRepository;
    private final AuditLogService auditLogService;

    /** Current policy + what the last run did (never mutates anything). */
    @GetMapping("/evidence-cleanup/status")
    public ResponseEntity<Map<String, Object>> status() {
        EvidenceRetentionService.RetentionPolicy policy = evidenceRetentionService.resolvePolicy();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("enabled", policy.enabled());
        body.put("dryRun", policy.dryRun());
        body.put("evidenceRetentionDays", policy.evidenceDays());
        body.put("logRetentionDays", policy.logDays());
        body.put("batch", policy.batch());
        body.put("evidenceNotice", EvidenceRetentionService.EVIDENCE_NOTICE);
        body.put("lastRun", toMap(evidenceRetentionService.getLastRun()));
        return ResponseEntity.ok(body);
    }

    /**
     * Manual trigger. {@code {"dryRun": true}} reports exactly what a real run would
     * change and writes nothing; {@code {"dryRun": false}} executes it; omitting the body
     * honours the stored dry-run setting.
     */
    @PostMapping("/evidence-cleanup/run")
    public ResponseEntity<Map<String, Object>> run(
            @RequestBody(required = false) Map<String, Object> body,
            @AuthenticationPrincipal UserDetails principal) {
        Boolean dryRun = null;
        if (body != null && body.containsKey("dryRun")) {
            dryRun = Boolean.TRUE.equals(body.get("dryRun"));
        }
        EvidenceCleanupRunSummary summary = evidenceRetentionService.runCleanup(dryRun);
        Map<String, Object> response = toMap(summary);
        if (summary != null && EvidenceRetentionService.MODE_FAILED.equals(summary.getMode())) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
        return ResponseEntity.ok(response);
    }

    /**
     * Puts (or clears) a compliance hold on one session. While the hold is in the future the
     * retention sweep skips every violation row of that session - evidence and events.
     */
    @PutMapping("/proctoring/sessions/{sessionId}/evidence-hold")
    public ResponseEntity<Map<String, Object>> setEvidenceHold(
            @PathVariable String sessionId,
            @RequestBody(required = false) Map<String, Object> body,
            @AuthenticationPrincipal UserDetails principal) {
        ProctoringSession session = proctoringSessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        Map<String, Object> request = body == null ? Map.of() : body;
        LocalDateTime previous = session.getHoldUntil();
        LocalDateTime next = null;
        if (request.containsKey("holdUntil") && request.get("holdUntil") != null) {
            try {
                next = LocalDateTime.parse(String.valueOf(request.get("holdUntil")));
            } catch (DateTimeException | IllegalArgumentException ex) {
                // DateTimeParseException is a DateTimeException, not an IllegalArgumentException -
                // without this the malformed value escaped as an unhandled 500.
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "holdUntil must be an ISO date-time (yyyy-MM-ddTHH:mm:ss)");
            }
        } else if (!request.containsKey("holdUntil") && !Boolean.TRUE.equals(request.get("clear"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "holdUntil (ISO date-time) or clear=true is required");
        }
        session.setHoldUntil(next);
        proctoringSessionRepository.save(session);

        auditLogService.logEvent(
                principal == null ? "unknown" : principal.getUsername(),
                "ADMIN",
                "EVIDENCE",
                session.getSessionId(),
                next == null ? "EVIDENCE_HOLD_CLEARED" : "EVIDENCE_HOLD_SET",
                Map.of("holdUntil", String.valueOf(previous)),
                Map.of("holdUntil", String.valueOf(next)),
                null,
                null,
                "Retention hold");

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("sessionId", session.getSessionId());
        response.put("holdUntil", session.getHoldUntil());
        response.put("message", session.getHoldUntil() == null
                ? "Hold cleared - this session is eligible for retention again"
                : "Hold set - retention will skip this session until " + session.getHoldUntil());
        return ResponseEntity.ok(response);
    }

    private static Map<String, Object> toMap(EvidenceCleanupRunSummary summary) {
        Map<String, Object> map = new HashMap<>();
        if (summary == null) {
            map.put("mode", "NOT_RUN_YET");
            map.put("message", "No cleanup run has happened in this process yet.");
            return map;
        }
        map.put("mode", summary.getMode());
        map.put("startedAt", summary.getStartedAt());
        map.put("finishedAt", summary.getFinishedAt());
        map.put("durationMs", summary.getDurationMs());
        map.put("enabled", summary.getEnabled());
        map.put("dryRun", summary.getDryRun());
        map.put("evidenceRetentionDays", summary.getEvidenceRetentionDays());
        map.put("logRetentionDays", summary.getLogRetentionDays());
        map.put("evidenceCutoff", summary.getEvidenceCutoff());
        map.put("logCutoff", summary.getLogCutoff());
        map.put("batch", summary.getBatch());
        map.put("deleteCandidates", summary.getDeleteCandidates());
        map.put("stripCandidates", summary.getStripCandidates());
        map.put("protectedByHoldOrLiveSession", summary.getProtectedByHoldOrLiveSession());
        map.put("deleted", summary.getDeleted());
        map.put("stripped", summary.getStripped());
        map.put("sessionsPurged", summary.getSessionsPurged());
        // True when the batch cap, not the data, ended a phase: the run "completed"
        // without processing the whole eligible population.
        map.put("partialWork", summary.getPartialWork());
        map.put("message", summary.getMessage());
        return map;
    }
}