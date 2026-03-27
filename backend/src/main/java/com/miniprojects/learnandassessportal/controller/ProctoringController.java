<<<<<<< Updated upstream
package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.*;
import com.miniprojects.learnandassessportal.service.ProctoringService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/proctoring")
public class ProctoringController {

    private final ProctoringService proctoringService;

    public ProctoringController(ProctoringService proctoringService) {
        this.proctoringService = proctoringService;
    }

    // ─── Session Lifecycle ────────────────────────────────────────

    @PostMapping("/sessions/start")
    public ResponseEntity<StartProctoringSessionResponse> startSession(
            @RequestBody StartProctoringSessionRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(proctoringService.startSession(request, userDetails.getUsername()));
    }

    @GetMapping("/sessions/{sessionId}/status")
    public ResponseEntity<Map<String, Object>> getSessionStatus(
            @PathVariable String sessionId) {
        return ResponseEntity.ok(proctoringService.getSessionStatus(sessionId));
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

    @PostMapping("/sessions/{sessionId}/start-exam")
    public ResponseEntity<StartApprovedSessionResponse> startApprovedSession(
            @PathVariable String sessionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.startApprovedSession(sessionId, userDetails.getUsername()));
    }

    @PostMapping("/sessions/{sessionId}/heartbeat")
    public ResponseEntity<Map<String, Object>> heartbeat(
            @PathVariable String sessionId,
            @RequestBody HeartbeatRequest request,
            @RequestHeader("X-Session-Token") String sessionToken) {
        return ResponseEntity.ok(proctoringService.heartbeat(sessionId, sessionToken, request));
    }

    @PostMapping("/sessions/{sessionId}/end")
    public ResponseEntity<EndProctoringSessionResponse> endSession(
            @PathVariable String sessionId) {
        return ResponseEntity.ok(proctoringService.endSession(sessionId));
    }

    // ─── Faculty Approval ─────────────────────────────────────────

    @GetMapping("/sessions/pending")
    public ResponseEntity<List<Map<String, Object>>> getPendingSessions(
            @RequestParam(required = false) Long assessmentId) {
        return ResponseEntity.ok(proctoringService.getPendingSessions(assessmentId));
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

    @GetMapping("/sessions/monitor")
    public ResponseEntity<List<Map<String, Object>>> getMonitorSessions(
            @RequestParam(required = false) Long assessmentId) {
        return ResponseEntity.ok(proctoringService.getMonitorSessions(assessmentId));
    }
    // ── Live Frame Feeds (Faculty Dashboard) ──────────────────────

    @GetMapping("/sessions/{sessionId}/latest-frame")
    public ResponseEntity<Map<String, String>> getLatestWebcamFrame(
            @PathVariable String sessionId) {
        Map<String, String> result = proctoringService.getLatestWebcamFrame(sessionId);
        if (result.isEmpty()) return ResponseEntity.noContent().build();
        return ResponseEntity.ok(result);
    }

    // ─── Frame Analysis ───────────────────────────────────────────

    @PostMapping("/sessions/{sessionId}/analyze-frame")
    public ResponseEntity<AnalyzeFrameResponse> analyzeFrame(
            @PathVariable String sessionId,
            @RequestBody AnalyzeFrameRequest request,
            @RequestHeader("X-Session-Token") String sessionToken) {
        return ResponseEntity.ok(proctoringService.analyzeFrame(sessionId, sessionToken, request));
    }

    @PostMapping("/sessions/{sessionId}/analyze-audio")
    public ResponseEntity<AnalyzeFrameResponse> analyzeAudio(
            @PathVariable String sessionId,
            @RequestBody AnalyzeAudioRequest request,
            @RequestHeader("X-Session-Token") String sessionToken) {
        return ResponseEntity.ok(proctoringService.analyzeAudio(sessionId, sessionToken, request));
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
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.updateMediaStatus(sessionId, request, userDetails.getUsername()));
    }

    // ─── Violations ───────────────────────────────────────────────

    @PostMapping("/violations/report")
    public ResponseEntity<ProctoringViolationDto> reportViolation(
            @RequestBody ReportViolationRequest request) {
        return ResponseEntity.ok(proctoringService.reportViolation(request));
    }

    @GetMapping("/sessions/{sessionId}/logs")
    public ResponseEntity<ProctoringSessionLogsResponse> getSessionLogs(
            @PathVariable String sessionId) {
        return ResponseEntity.ok(proctoringService.getSessionLogs(sessionId));
    }

    @GetMapping("/assessments/{assessmentId}/logs")
    public ResponseEntity<List<ProctoringViolationDto>> getAssessmentLogs(
            @PathVariable Long assessmentId) {
        return ResponseEntity.ok(proctoringService.getAssessmentLogs(assessmentId));
    }

    @GetMapping("/assessments/{assessmentId}/summary")
    public ResponseEntity<Map<String, Object>> getAssessmentSummary(
            @PathVariable Long assessmentId) {
        return ResponseEntity.ok(proctoringService.getAssessmentSummary(assessmentId));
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
}
=======
package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.*;
import com.miniprojects.learnandassessportal.service.ProctoringService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/proctoring")
public class ProctoringController {

    private final ProctoringService proctoringService;

    public ProctoringController(ProctoringService proctoringService) {
        this.proctoringService = proctoringService;
    }

    // ─── Session Lifecycle ────────────────────────────────────────

    @PostMapping("/sessions/start")
    public ResponseEntity<StartProctoringSessionResponse> startSession(
            @RequestBody StartProctoringSessionRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(proctoringService.startSession(request, userDetails.getUsername()));
    }

    @GetMapping("/sessions/{sessionId}/status")
    public ResponseEntity<Map<String, Object>> getSessionStatus(
            @PathVariable String sessionId) {
        return ResponseEntity.ok(proctoringService.getSessionStatus(sessionId));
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

    @PostMapping("/sessions/{sessionId}/start-exam")
    public ResponseEntity<StartApprovedSessionResponse> startApprovedSession(
            @PathVariable String sessionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.startApprovedSession(sessionId, userDetails.getUsername()));
    }

    @PostMapping("/sessions/{sessionId}/heartbeat")
    public ResponseEntity<Map<String, Object>> heartbeat(
            @PathVariable String sessionId,
            @RequestBody HeartbeatRequest request,
            @RequestHeader("X-Session-Token") String sessionToken) {
        return ResponseEntity.ok(proctoringService.heartbeat(sessionId, sessionToken, request));
    }

    @PostMapping("/sessions/{sessionId}/end")
    public ResponseEntity<EndProctoringSessionResponse> endSession(
            @PathVariable String sessionId) {
        return ResponseEntity.ok(proctoringService.endSession(sessionId));
    }

    // ─── Faculty Approval ─────────────────────────────────────────

    @GetMapping("/sessions/pending")
    public ResponseEntity<List<Map<String, Object>>> getPendingSessions(
            @RequestParam(required = false) Long assessmentId) {
        return ResponseEntity.ok(proctoringService.getPendingSessions(assessmentId));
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

    @GetMapping("/sessions/monitor")
    public ResponseEntity<List<Map<String, Object>>> getMonitorSessions(
            @RequestParam(required = false) Long assessmentId) {
        return ResponseEntity.ok(proctoringService.getMonitorSessions(assessmentId));
    }
    // ── Live Frame Feeds (Faculty Dashboard) ──────────────────────

    @GetMapping("/sessions/{sessionId}/latest-frame")
    public ResponseEntity<Map<String, String>> getLatestWebcamFrame(
            @PathVariable String sessionId) {
        Map<String, String> result = proctoringService.getLatestWebcamFrame(sessionId);
        if (result.isEmpty()) return ResponseEntity.noContent().build();
        return ResponseEntity.ok(result);
    }

    // ─── Frame Analysis ───────────────────────────────────────────

    @PostMapping("/sessions/{sessionId}/analyze-frame")
    public ResponseEntity<AnalyzeFrameResponse> analyzeFrame(
            @PathVariable String sessionId,
            @RequestBody AnalyzeFrameRequest request,
            @RequestHeader("X-Session-Token") String sessionToken) {
        return ResponseEntity.ok(proctoringService.analyzeFrame(sessionId, sessionToken, request));
    }

    @PostMapping("/sessions/{sessionId}/analyze-audio")
    public ResponseEntity<AnalyzeFrameResponse> analyzeAudio(
            @PathVariable String sessionId,
            @RequestBody AnalyzeAudioRequest request,
            @RequestHeader("X-Session-Token") String sessionToken) {
        return ResponseEntity.ok(proctoringService.analyzeAudio(sessionId, sessionToken, request));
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
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(proctoringService.updateMediaStatus(sessionId, request, userDetails.getUsername()));
    }

    // ─── Violations ───────────────────────────────────────────────

    @PostMapping("/violations/report")
    public ResponseEntity<ProctoringViolationDto> reportViolation(
            @RequestBody ReportViolationRequest request) {
        return ResponseEntity.ok(proctoringService.reportViolation(request));
    }

    @GetMapping("/sessions/{sessionId}/logs")
    public ResponseEntity<ProctoringSessionLogsResponse> getSessionLogs(
            @PathVariable String sessionId) {
        return ResponseEntity.ok(proctoringService.getSessionLogs(sessionId));
    }

    @GetMapping("/assessments/{assessmentId}/logs")
    public ResponseEntity<List<ProctoringViolationDto>> getAssessmentLogs(
            @PathVariable Long assessmentId) {
        return ResponseEntity.ok(proctoringService.getAssessmentLogs(assessmentId));
    }

    @GetMapping("/assessments/{assessmentId}/summary")
    public ResponseEntity<Map<String, Object>> getAssessmentSummary(
            @PathVariable Long assessmentId) {
        return ResponseEntity.ok(proctoringService.getAssessmentSummary(assessmentId));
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
}
>>>>>>> Stashed changes
