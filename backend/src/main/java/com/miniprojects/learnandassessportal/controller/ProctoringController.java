package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.*;
import com.miniprojects.learnandassessportal.security.AiIngestSecurityService;
import com.miniprojects.learnandassessportal.service.ProctoringService;
import com.miniprojects.learnandassessportal.service.RateLimiterService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import jakarta.servlet.http.HttpServletRequest;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/proctoring")
public class ProctoringController {

    private final ProctoringService proctoringService;
    private final AiIngestSecurityService aiIngestSecurityService;
    private final RateLimiterService rateLimiterService;
    private final ObjectMapper objectMapper;

    @Value("${proctoring.rate-limit.frame-per-minute:120}")
    private int framePerMinute;

    @Value("${proctoring.rate-limit.audio-per-minute:60}")
    private int audioPerMinute;

    @Value("${proctoring.rate-limit.heartbeat-per-minute:120}")
    private int heartbeatPerMinute;

    @Value("${proctoring.rate-limit.violation-per-minute:30}")
    private int violationPerMinute;

    @Value("${proctoring.rate-limit.ingest-per-minute:300}")
    private int ingestPerMinute;

    public ProctoringController(
            ProctoringService proctoringService,
            AiIngestSecurityService aiIngestSecurityService,
            RateLimiterService rateLimiterService,
            ObjectMapper objectMapper) {
        this.proctoringService = proctoringService;
        this.aiIngestSecurityService = aiIngestSecurityService;
        this.rateLimiterService = rateLimiterService;
        this.objectMapper = objectMapper;
    }

    // ─── Session Lifecycle ────────────────────────────────────────

    @PostMapping("/sessions/start")
    public ResponseEntity<StartProctoringSessionResponse> startSession(
            @RequestBody StartProctoringSessionRequest request,
            @AuthenticationPrincipal UserDetails userDetails,
            HttpServletRequest httpRequest) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        requireDesktop(httpRequest);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(proctoringService.startSession(request, userDetails.getUsername(), httpRequest.getRemoteAddr()));
    }

    @GetMapping("/sessions/{sessionId}/status")
    public ResponseEntity<Map<String, Object>> getSessionStatus(
            @PathVariable String sessionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.getSessionStatus(sessionId, userDetails.getUsername()));
    }

    @GetMapping("/sessions/my-active")
    public ResponseEntity<Map<String, Object>> getMyActiveSession(
            @RequestParam(required = false) Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.getMyActiveSession(assessmentId, userDetails.getUsername()));
    }

    @GetMapping("/assessments/{assessmentId}/blocked")
    public ResponseEntity<Map<String, Object>> isStudentBlockedForAssessment(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        boolean blocked = proctoringService.isStudentBlockedForAssessment(assessmentId, userDetails.getUsername());
        return ResponseEntity.ok(Map.of("blocked", blocked));
    }

    @GetMapping("/integration/health")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    public ResponseEntity<Map<String, Object>> getIntegrationHealth() {
        return ResponseEntity.ok(proctoringService.getIntegrationHealth());
    }

    @PostMapping("/sessions/{sessionId}/start-exam")
    public ResponseEntity<StartApprovedSessionResponse> startApprovedSession(
            @PathVariable String sessionId,
            @AuthenticationPrincipal UserDetails userDetails,
            HttpServletRequest httpRequest) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        requireDesktop(httpRequest);
        return ResponseEntity.ok(proctoringService.startApprovedSession(sessionId, userDetails.getUsername()));
    }

    @PostMapping("/sessions/{sessionId}/heartbeat")
    public ResponseEntity<Map<String, Object>> heartbeat(
            @PathVariable String sessionId,
            @RequestBody HeartbeatRequest request,
            @RequestHeader("X-Session-Token") String sessionToken,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        rateLimiterService.assertAllowed("heartbeat:" + sessionId, heartbeatPerMinute, 60);
        return ResponseEntity
                .ok(proctoringService.heartbeat(sessionId, sessionToken, request, userDetails.getUsername()));
    }

    @PostMapping("/sessions/{sessionId}/end")
    public ResponseEntity<EndProctoringSessionResponse> endSession(
            @PathVariable String sessionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.endSessionByStudent(sessionId, userDetails.getUsername()));
    }

    // ─── Faculty Approval ─────────────────────────────────────────

    @GetMapping("/sessions/pending")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    public ResponseEntity<List<Map<String, Object>>> getPendingSessions(
            @RequestParam(required = false) Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        String instructorEmail = userDetails == null ? null
                : (userDetails.getAuthorities().stream()
                        .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")) ? null : userDetails.getUsername());
        return ResponseEntity.ok(proctoringService.getPendingSessions(assessmentId, instructorEmail));
    }

    @PostMapping("/sessions/{sessionId}/approve")
    public ResponseEntity<Map<String, Object>> approveSession(
            @PathVariable String sessionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.approveSession(sessionId, userDetails.getUsername()));
    }

    @PostMapping("/sessions/{sessionId}/reject")
    public ResponseEntity<Map<String, Object>> rejectSession(
            @PathVariable String sessionId,
            @RequestBody(required = false) Map<String, String> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        String reason = body != null ? body.get("reason") : null;
        return ResponseEntity.ok(proctoringService.rejectSession(sessionId, reason, userDetails.getUsername()));
    }

    // ─── Monitoring ───────────────────────────────────────────────

    @GetMapping("/sessions/{sessionId}/latest-frame")
    public ResponseEntity<Map<String, String>> getLatestWebcamFrame(
            @PathVariable String sessionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Map<String, String> result = proctoringService.getLatestWebcamFrame(sessionId, userDetails.getUsername());
        if (result.isEmpty()) return ResponseEntity.noContent().build();
        return ResponseEntity.ok(result);
    }

    @GetMapping("/sessions/monitor")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    public ResponseEntity<List<Map<String, Object>>> getMonitorSessions(
            @RequestParam(required = false) Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        String instructorEmail = userDetails == null ? null
                : (userDetails.getAuthorities().stream()
                        .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")) ? null : userDetails.getUsername());
        return ResponseEntity.ok(proctoringService.getMonitorSessions(assessmentId, instructorEmail));
    }

    // ─── Frame Analysis ───────────────────────────────────────────

    @PostMapping("/sessions/{sessionId}/analyze-frame")
    public ResponseEntity<AnalyzeFrameResponse> analyzeFrame(
            @PathVariable String sessionId,
            @RequestBody AnalyzeFrameRequest request,
            @RequestHeader("X-Session-Token") String sessionToken,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        rateLimiterService.assertAllowed("frame:" + sessionId, framePerMinute, 60);
        return ResponseEntity
                .ok(proctoringService.analyzeFrame(sessionId, sessionToken, request, userDetails.getUsername()));
    }

    @PostMapping("/sessions/{sessionId}/analyze-audio")
    public ResponseEntity<AnalyzeFrameResponse> analyzeAudio(
            @PathVariable String sessionId,
            @RequestBody AnalyzeAudioRequest request,
            @RequestHeader("X-Session-Token") String sessionToken,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        rateLimiterService.assertAllowed("audio:" + sessionId, audioPerMinute, 60);
        return ResponseEntity
                .ok(proctoringService.analyzeAudio(sessionId, sessionToken, request, userDetails.getUsername()));
    }

    @PostMapping("/sessions/{sessionId}/register-face")
    public ResponseEntity<Map<String, Object>> registerFace(
            @PathVariable String sessionId,
            @RequestBody RegisterFaceRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.registerFace(sessionId, request, userDetails.getUsername()));
    }

    @PatchMapping("/sessions/{sessionId}/media-status")
    public ResponseEntity<Map<String, Object>> updateMediaStatus(
            @PathVariable String sessionId,
            @RequestBody UpdateMediaStatusRequest request,
            @RequestHeader(value = "X-Session-Token", required = false) String sessionToken,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.updateMediaStatus(sessionId, request, userDetails.getUsername(), sessionToken));
    }

    // ─── Violations ───────────────────────────────────────────────

    @PostMapping("/violations/report")
    public ResponseEntity<ProctoringViolationDto> reportViolation(
            @RequestBody ReportViolationRequest request,
            @RequestHeader("X-Session-Token") String sessionToken,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        rateLimiterService.assertAllowed("violation:" + request.getSessionId(), violationPerMinute, 60);
        return ResponseEntity.ok(proctoringService.reportViolation(request, sessionToken, userDetails.getUsername()));
    }

    @PostMapping("/violations/ingest")
    public ResponseEntity<ProctoringViolationDto> ingestViolationFromAi(@RequestBody String rawBody) {
        // HMAC validation already performed once in AiIngestFilter (records the nonce for
        // replay protection and sets the AI-engine principal). Re-validating here would
        // trigger a false "replay detected" because the nonce is recorded on the first pass.
        ReportViolationRequest request;
        try {
            request = objectMapper.readValue(rawBody, ReportViolationRequest.class);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid payload");
        }

        rateLimiterService.assertAllowed("ingest:" + request.getSessionId(), ingestPerMinute, 60);
        return ResponseEntity.ok(proctoringService.reportViolationFromAi(request));
    }

    @GetMapping("/sessions/{sessionId}/logs")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    public ResponseEntity<ProctoringSessionLogsResponse> getSessionLogs(
            @PathVariable String sessionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.getSessionLogs(sessionId, userDetails.getUsername()));
    }

    @GetMapping("/assessments/{assessmentId}/logs")
    public ResponseEntity<List<ProctoringViolationDto>> getAssessmentLogs(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.getAssessmentLogs(assessmentId, userDetails.getUsername()));
    }

    @GetMapping("/assessments/{assessmentId}/summary")
    public ResponseEntity<Map<String, Object>> getAssessmentSummary(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.getAssessmentSummary(assessmentId, userDetails.getUsername()));
    }

    @GetMapping("/assessments/all/logs")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    public ResponseEntity<List<ProctoringViolationDto>> getAllAssessmentLogs(
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.getAllAssessmentLogs(userDetails.getUsername()));
    }

    @GetMapping("/assessments/all/summary")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    public ResponseEntity<Map<String, Object>> getAllAssessmentSummary(
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.getAllAssessmentSummary(userDetails.getUsername()));
    }

    // ─── Faculty Actions ──────────────────────────────────────────

    @PostMapping("/sessions/{sessionId}/warn")
    public ResponseEntity<Map<String, Object>> warnStudent(
            @PathVariable String sessionId,
            @RequestParam(defaultValue = "Warning from faculty") String message,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.warnStudent(sessionId, message, userDetails.getUsername()));
    }

    @PostMapping("/sessions/{sessionId}/terminate")
    public ResponseEntity<EndProctoringSessionResponse> terminateSession(
            @PathVariable String sessionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.terminateSessionByFaculty(sessionId, userDetails.getUsername()));
    }

    @PostMapping("/sessions/{sessionId}/flag")
    public ResponseEntity<Map<String, Object>> flagSession(
            @PathVariable String sessionId,
            @RequestBody(required = false) Map<String, String> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        String reason = body != null ? body.get("reason") : null;
        return ResponseEntity.ok(proctoringService.flagSession(sessionId, reason, userDetails.getUsername()));
    }

    @PostMapping("/sessions/{sessionId}/mark-invalid")
    public ResponseEntity<Map<String, Object>> markInvalid(
            @PathVariable String sessionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.markInvalid(sessionId, userDetails.getUsername()));
    }

    @PostMapping("/sessions/{sessionId}/allow-rejoin")
    public ResponseEntity<Map<String, Object>> allowRejoin(
            @PathVariable String sessionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.allowRejoinByInstructor(sessionId, userDetails.getUsername()));
    }

    @PostMapping("/sessions/{sessionId}/override")
    public ResponseEntity<Map<String, Object>> reviewBlockedSession(
            @PathVariable String sessionId,
            @RequestBody(required = false) ProctoringOverrideRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.reviewBlockedSession(sessionId, request, userDetails.getUsername()));
    }

    private void requireDesktop(HttpServletRequest httpRequest) {
        String userAgent = httpRequest.getHeader("User-Agent");
        if (!com.miniprojects.learnandassessportal.util.DeviceDetector.isDesktop(userAgent)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "The secure assessment can only be attempted on a desktop or laptop computer");
        }
    }

}
