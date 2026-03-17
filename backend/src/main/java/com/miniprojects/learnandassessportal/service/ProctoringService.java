package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.dto.*;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.model.ProctoringViolation;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ProctoringService {

    private final ProctoringSessionRepository sessionRepository;
    private final ProctoringViolationRepository violationRepository;
    private final AssessmentRepository assessmentRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final SimpMessagingTemplate messagingTemplate;
    private final FrameCacheService frameCacheService;

    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${ai.service.url:http://localhost:5000}")
    private String aiServiceUrl;

    @Value("${proctoring.heartbeat-timeout-seconds:45}")
    private long heartbeatTimeoutSeconds;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @Transactional
    public StartProctoringSessionResponse startSession(StartProctoringSessionRequest request, String authenticatedEmail) {
        if (request.getAssessmentId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "assessmentId is required");
        }

        Assessment assessment = assessmentRepository.findById(request.getAssessmentId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));

        // Resolve student from authenticated user if not provided in request
        User student;
        if (request.getStudentId() != null) {
            student = userRepository.findById(request.getStudentId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        } else {
            student = userRepository.findByEmail(authenticatedEmail)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Authenticated user not found"));
        }

        if (student.getRole() != User.Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only student sessions are supported");
        }

        terminateAnyActiveStudentSession(assessment.getAssessmentId(), student.getUserId());

        ProctoringSession session = ProctoringSession.builder()
                .sessionId(UUID.randomUUID().toString())
                .assessment(assessment)
                .student(student)
                .referenceEmbedding(request.getReferenceEmbedding())
                .webcamReady(Boolean.TRUE.equals(request.getWebcamReady()))
                .approvalStatus(ProctoringSession.ApprovalStatus.PENDING)
                .status(ProctoringSession.SessionStatus.PENDING_APPROVAL)
                .build();

        session = sessionRepository.save(session);
        publishSessionState(session, "REQUESTED");

        return StartProctoringSessionResponse.builder()
                .sessionId(session.getSessionId())
                .assessmentId(assessment.getAssessmentId())
                .studentId(student.getUserId())
                .status(session.getStatus().name())
                .startedAt(session.getStartedAt())
                .build();
    }

        @Transactional(readOnly = true)
        public Map<String, Object> getSessionStatus(String sessionId) {
        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));
        return toSessionPayload(session, "STATUS");
        }

        @Transactional
    public StartApprovedSessionResponse startApprovedSession(String sessionId, String studentEmail) {
        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        if (studentEmail == null || session.getStudent() == null
                || !session.getStudent().getEmail().equalsIgnoreCase(studentEmail)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed to start this session");
        }

        if (session.getApprovalStatus() != ProctoringSession.ApprovalStatus.APPROVED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Session not approved by faculty");
        }

        if (session.getStatus() != ProctoringSession.SessionStatus.APPROVED
            && session.getStatus() != ProctoringSession.SessionStatus.PENDING_APPROVAL
            && session.getStatus() != ProctoringSession.SessionStatus.IN_PROGRESS
            && session.getStatus() != ProctoringSession.SessionStatus.RECONNECTED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Session cannot be started in current state");
        }

        session.setStatus(ProctoringSession.SessionStatus.IN_PROGRESS);
        String sessionToken = generateSessionToken();
        session.setSessionTokenHash(hashToken(sessionToken));
        session.setLastHeartbeatAt(LocalDateTime.now());
        session = sessionRepository.save(session);
        publishSessionState(session, "STARTED");

        return StartApprovedSessionResponse.builder()
            .sessionId(session.getSessionId())
            .status(session.getStatus().name())
            .startedAt(session.getStartedAt())
            .sessionToken(sessionToken)
            .build();
        }

        @Transactional(readOnly = true)
        public List<Map<String, Object>> getPendingSessions(Long assessmentId) {
        List<ProctoringSession> sessions;
        if (assessmentId == null) {
            sessions = sessionRepository.findByApprovalStatusOrderByStartedAtDesc(
                ProctoringSession.ApprovalStatus.PENDING
            );
        } else {
            sessions = sessionRepository.findByAssessment_AssessmentIdAndApprovalStatusOrderByStartedAtDesc(
                assessmentId,
                ProctoringSession.ApprovalStatus.PENDING
            );
        }

        return sessions.stream()
            .map(s -> toSessionPayload(s, "PENDING"))
            .toList();
        }

        @Transactional
        public Map<String, Object> approveSession(String sessionId, String facultyEmail) {
        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        User faculty = findFacultyByEmail(facultyEmail);

        if (session.getApprovalStatus() == ProctoringSession.ApprovalStatus.REJECTED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rejected session cannot be approved");
        }

        session.setApprovalStatus(ProctoringSession.ApprovalStatus.APPROVED);
        session.setStatus(ProctoringSession.SessionStatus.APPROVED);
        session.setApprovedBy(faculty);
        session.setApprovedAt(LocalDateTime.now());
        session = sessionRepository.save(session);

        publishSessionState(session, "APPROVED");
        return toSessionPayload(session, "APPROVED");
        }

        @Transactional
        public Map<String, Object> rejectSession(String sessionId, String reason, String facultyEmail) {
        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        User faculty = findFacultyByEmail(facultyEmail);

        session.setApprovalStatus(ProctoringSession.ApprovalStatus.REJECTED);
        session.setStatus(ProctoringSession.SessionStatus.REJECTED);
        session.setRejectedBy(faculty);
        session.setRejectedAt(LocalDateTime.now());
        session.setRejectionReason(reason == null ? "Rejected by faculty" : reason);
        session = sessionRepository.save(session);

        publishSessionState(session, "REJECTED");
        return toSessionPayload(session, "REJECTED");
        }

        @Transactional(readOnly = true)
        public List<Map<String, Object>> getMonitorSessions(Long assessmentId) {
        List<ProctoringSession.SessionStatus> monitorStatuses = List.of(
            ProctoringSession.SessionStatus.APPROVED,
            ProctoringSession.SessionStatus.IN_PROGRESS
        );

        List<ProctoringSession> sessions = assessmentId == null
            ? sessionRepository.findByStatusInOrderByStartedAtDesc(monitorStatuses)
            : sessionRepository.findByAssessment_AssessmentIdAndStatusInOrderByStartedAtDesc(assessmentId, monitorStatuses);

        // Fetch latest violation per session in one query
        List<String> sessionIds = sessions.stream().map(ProctoringSession::getSessionId).toList();
        Map<String, ProctoringViolation> latestViolations = new HashMap<>();
        if (!sessionIds.isEmpty()) {
            List<ProctoringViolation> violations = violationRepository.findBySession_SessionIdInOrderByDetectedAtDesc(sessionIds);
            for (ProctoringViolation v : violations) {
                latestViolations.putIfAbsent(v.getSession().getSessionId(), v);
            }
        }

        return sessions.stream()
            .map(s -> {
                Map<String, Object> payload = toSessionPayload(s, "LIVE");
                ProctoringViolation latestViolation = latestViolations.get(s.getSessionId());
                if (latestViolation != null) {
                    payload.put("latestViolationType", latestViolation.getViolationType());
                    payload.put("latestViolationDetails", latestViolation.getDetails());
                    payload.put("latestViolationSeverity", latestViolation.getSeverity());
                    payload.put("latestViolationAt", latestViolation.getDetectedAt());
                }
                return payload;
            })
            .toList();
        }

    @Transactional
    public AnalyzeFrameResponse analyzeFrame(String sessionId, String sessionToken, AnalyzeFrameRequest request) {
        ProctoringSession session = findAnalyzableSession(sessionId, sessionToken);

        if (request.getFrameBase64() == null || request.getFrameBase64().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "frameBase64 is required");
        }

        // Cache latest webcam frame for faculty live feed
        frameCacheService.cacheWebcamFrame(sessionId, request.getFrameBase64());

        Map<String, Object> aiResponse = callAiService(session, request);

        List<Map<String, Object>> violationsRaw = objectMapper.convertValue(
                aiResponse.getOrDefault("violations", List.of()),
                new TypeReference<>() {}
        );

        List<ProctoringViolationDto> violationDtos = new ArrayList<>();

        for (Map<String, Object> item : violationsRaw) {
            String violationType = String.valueOf(item.getOrDefault("violation", "UNKNOWN"));
            String severity = String.valueOf(item.getOrDefault("severity", "MEDIUM"));
            Double confidence = toDouble(item.get("confidence"));
            String details = String.valueOf(item.getOrDefault("details", ""));
            String frameId = request.getFrameId();

            ProctoringViolation violation = ProctoringViolation.builder()
                    .session(session)
                    .violationType(violationType)
                    .severity(severity)
                    .confidence(confidence)
                    .details(details)
                    .frameId(frameId)
                    .build();

            violation = violationRepository.save(violation);

            violationDtos.add(ProctoringViolationDto.builder()
                    .violationType(violation.getViolationType())
                    .severity(violation.getSeverity())
                    .confidence(violation.getConfidence())
                    .details(violation.getDetails())
                    .frameId(violation.getFrameId())
                    .timestamp(violation.getDetectedAt())
                    .build());
        }

        session.setTotalViolations(session.getTotalViolations() + violationDtos.size());
        session.setLastFrameAt(LocalDateTime.now());
        if (!violationDtos.isEmpty()) {
            session.setRiskScore(Math.min(100.0, session.getRiskScore() + (violationDtos.size() * 5.0)));
        }
        sessionRepository.save(session);

        if (!violationDtos.isEmpty()) {
            Map<String, Object> alertPayload = new HashMap<>();
            alertPayload.put("event", "ALERT");
            alertPayload.put("sessionId", session.getSessionId());
            alertPayload.put("assessmentId", session.getAssessment().getAssessmentId());
            alertPayload.put("studentId", session.getStudent().getUserId());
            alertPayload.put("studentName", session.getStudent().getFullName());
            alertPayload.put("violations", violationDtos);
            alertPayload.put("totalViolations", session.getTotalViolations());
            alertPayload.put("at", LocalDateTime.now().toString());
            messagingTemplate.convertAndSend(
                    "/topic/proctoring/assessment/" + session.getAssessment().getAssessmentId() + "/alerts",
                    alertPayload
            );
        }
        publishSessionState(session, "FRAME_ANALYZED");

        Long processingMs = toLong(aiResponse.getOrDefault("processing_ms", 0));

        return AnalyzeFrameResponse.builder()
                .sessionId(session.getSessionId())
                .processingMs(processingMs)
                .totalViolations(session.getTotalViolations())
                .violations(violationDtos)
                .build();
    }

    @Transactional
    public EndProctoringSessionResponse endSession(String sessionId) {
        return endSession(sessionId, null);
    }

    @Transactional
    public EndProctoringSessionResponse endSession(String sessionId, String facultyEmail) {
        if (facultyEmail != null) {
            findFacultyByEmail(facultyEmail);
        }

        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        if (session.getStatus() == ProctoringSession.SessionStatus.IN_PROGRESS) {
            session.setStatus(ProctoringSession.SessionStatus.COMPLETED);
        } else if (session.getStatus() == ProctoringSession.SessionStatus.PENDING_APPROVAL
                || session.getStatus() == ProctoringSession.SessionStatus.APPROVED) {
            session.setStatus(ProctoringSession.SessionStatus.TERMINATED);
        } else if (session.getStatus() == ProctoringSession.SessionStatus.ENDED) {
            // legacy value, keep as-is
        }
        session.setEndedAt(LocalDateTime.now());
        session.setSessionTokenHash(null);
        sessionRepository.save(session);
        frameCacheService.removeSession(session.getSessionId());
        publishSessionState(session, "ENDED");

        return EndProctoringSessionResponse.builder()
                .sessionId(session.getSessionId())
                .status(session.getStatus().name())
                .totalViolations(session.getTotalViolations())
                .endedAt(session.getEndedAt())
                .build();
    }

    @Transactional(readOnly = true)
    public ProctoringSessionLogsResponse getSessionLogs(String sessionId) {
        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        List<ProctoringViolationDto> logs = violationRepository.findBySession_SessionIdOrderByDetectedAtDesc(sessionId)
                .stream()
                .map(this::toDto)
                .toList();

        return ProctoringSessionLogsResponse.builder()
                .sessionId(session.getSessionId())
                .assessmentId(session.getAssessment().getAssessmentId())
                .studentId(session.getStudent().getUserId())
                .status(session.getStatus().name())
                .totalViolations(session.getTotalViolations())
                .startedAt(session.getStartedAt())
                .endedAt(session.getEndedAt())
                .logs(logs)
                .build();
    }

    @Transactional(readOnly = true)
    public List<ProctoringViolationDto> getAssessmentLogs(Long assessmentId) {
        return violationRepository.findBySession_Assessment_AssessmentIdOrderByDetectedAtDesc(assessmentId)
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public ProctoringViolationDto reportViolation(ReportViolationRequest request) {
        ProctoringSession session = sessionRepository.findBySessionId(request.getSessionId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        ProctoringViolation violation = ProctoringViolation.builder()
                .session(session)
                .violationType(request.getViolationType())
                .severity(request.getSeverity() == null ? "MEDIUM" : request.getSeverity())
                .confidence(request.getConfidence())
                .details(request.getDetails())
                .frameId(request.getFrameId())
                .build();

        violation = violationRepository.save(violation);
        session.setTotalViolations(session.getTotalViolations() + 1);
        sessionRepository.save(session);

        return toDto(violation);
    }

    // ─── Frame Cache Methods (Faculty Live Feed) ──────────────────────

    public Map<String, String> getLatestWebcamFrame(String sessionId) {
        String frame = frameCacheService.getWebcamFrame(sessionId);
        if (frame == null) return Map.of();
        return Map.of("frame", frame, "sessionId", sessionId);
    }

    public Map<String, Object> warnStudent(String sessionId, String message, String facultyEmail) {
        findFacultyByEmail(facultyEmail);

        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        Map<String, Object> payload = new HashMap<>();
        payload.put("event", "WARNING");
        payload.put("sessionId", session.getSessionId());
        payload.put("message", message);
        payload.put("at", LocalDateTime.now().toString());

        messagingTemplate.convertAndSend(
                "/topic/proctoring/session/" + session.getSessionId() + "/status",
                payload
        );

        return payload;
    }

    @Transactional
    public Map<String, Object> flagSession(String sessionId, String reason, String facultyEmail) {
        User faculty = findFacultyByEmail(facultyEmail);

        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        session.setFlagged(true);
        session.setFlagReason(reason);
        session.setFlaggedBy(faculty);
        session.setFlaggedAt(LocalDateTime.now());
        sessionRepository.save(session);
        publishSessionState(session, "FLAGGED");

        Map<String, Object> result = new HashMap<>();
        result.put("sessionId", session.getSessionId());
        result.put("flagged", true);
        result.put("flagReason", reason);
        result.put("flaggedAt", session.getFlaggedAt().toString());
        return result;
    }

    @Transactional
    public Map<String, Object> markInvalid(String sessionId, String facultyEmail) {
        User faculty = findFacultyByEmail(facultyEmail);

        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        session.setStatus(ProctoringSession.SessionStatus.INVALIDATED);
        session.setEndedAt(LocalDateTime.now());
        sessionRepository.save(session);
        frameCacheService.removeSession(session.getSessionId());
        publishSessionState(session, "INVALIDATED");

        Map<String, Object> result = new HashMap<>();
        result.put("sessionId", session.getSessionId());
        result.put("status", "INVALIDATED");
        result.put("endedAt", session.getEndedAt().toString());
        return result;
    }

    private ProctoringViolationDto toDto(ProctoringViolation violation) {
        return ProctoringViolationDto.builder()
                .violationType(violation.getViolationType())
                .severity(violation.getSeverity())
                .confidence(violation.getConfidence())
                .details(violation.getDetails())
                .frameId(violation.getFrameId())
                .timestamp(violation.getDetectedAt())
                .studentId(violation.getSession().getStudent().getUserId())
                .studentName(violation.getSession().getStudent().getFullName())
                .build();
    }

    private ProctoringSession findAnalyzableSession(String sessionId, String sessionToken) {
        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        validateSessionToken(session, sessionToken);
        boolean active = session.getStatus() == ProctoringSession.SessionStatus.IN_PROGRESS
                || session.getStatus() == ProctoringSession.SessionStatus.RECONNECTED;
        if (!active) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Session is not in progress");
        }
        return session;
    }

    @Transactional
    public Map<String, Object> heartbeat(String sessionId, String sessionToken, HeartbeatRequest request) {
        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));
        validateSessionToken(session, sessionToken);
        if (session.getStatus() != ProctoringSession.SessionStatus.IN_PROGRESS
                && session.getStatus() != ProctoringSession.SessionStatus.RECONNECTED
                && session.getStatus() != ProctoringSession.SessionStatus.APPROVED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Session is not active");
        }

        LocalDateTime now = LocalDateTime.now();
        if (session.getLastHeartbeatAt() != null) {
            long gapSeconds = java.time.Duration.between(session.getLastHeartbeatAt(), now).getSeconds();
            if (gapSeconds > heartbeatTimeoutSeconds) {
                session.setStatus(ProctoringSession.SessionStatus.RECONNECTED);
                session.setReconnectedAt(now);
            }
        }
        session.setLastHeartbeatAt(now);
        sessionRepository.save(session);
        publishSessionState(session, "HEARTBEAT");

        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", session.getSessionId());
        payload.put("status", session.getStatus().name());
        payload.put("lastHeartbeatAt", session.getLastHeartbeatAt());
        payload.put("reconnectedAt", session.getReconnectedAt());
        payload.put("clientTimestamp", request != null ? request.getClientTimestamp() : null);
        payload.put("networkState", request != null ? request.getNetworkState() : null);
        payload.put("deviceState", request != null ? request.getDeviceState() : null);
        return payload;
    }

    private void terminateAnyActiveStudentSession(Long assessmentId, Integer studentId) {
        List<ProctoringSession> existingSessions = sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(assessmentId)
                .stream()
                .filter(s -> Objects.equals(s.getStudent().getUserId(), studentId))
                .filter(s -> s.getStatus() == ProctoringSession.SessionStatus.PENDING_APPROVAL
                        || s.getStatus() == ProctoringSession.SessionStatus.APPROVED
                        || s.getStatus() == ProctoringSession.SessionStatus.IN_PROGRESS)
                .toList();

        if (existingSessions.isEmpty()) {
            return;
        }

        for (ProctoringSession existing : existingSessions) {
            existing.setStatus(ProctoringSession.SessionStatus.TERMINATED);
            existing.setEndedAt(LocalDateTime.now());
            sessionRepository.save(existing);
            publishSessionState(existing, "TERMINATED");
        }
    }

    private User findFacultyByEmail(String facultyEmail) {
        if (facultyEmail == null || facultyEmail.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Faculty identity is required");
        }

        User faculty = userRepository.findByEmail(facultyEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Faculty user not found"));

        if (faculty.getRole() != User.Role.FACULTY) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only faculty can review session requests");
        }
        return faculty;
    }

    private Map<String, Object> toSessionPayload(ProctoringSession session, String event) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("event", event);
        payload.put("sessionId", session.getSessionId());
        payload.put("assessmentId", session.getAssessment().getAssessmentId());
        payload.put("assessmentTitle", session.getAssessment().getTitle());
        payload.put("studentId", session.getStudent().getUserId());
        payload.put("studentName", session.getStudent().getFullName());
        payload.put("studentEmail", session.getStudent().getEmail());
        payload.put("status", session.getStatus().name());
        payload.put("approvalStatus", session.getApprovalStatus().name());
        payload.put("webcamReady", session.getWebcamReady());
        payload.put("totalViolations", session.getTotalViolations());
        payload.put("riskScore", session.getRiskScore());
        payload.put("startedAt", session.getStartedAt());
        payload.put("approvedAt", session.getApprovedAt());
        payload.put("rejectedAt", session.getRejectedAt());
        payload.put("lastFrameAt", session.getLastFrameAt());
        payload.put("lastHeartbeatAt", session.getLastHeartbeatAt());
        payload.put("reconnectedAt", session.getReconnectedAt());
        payload.put("rejectionReason", session.getRejectionReason());
        payload.put("flagged", session.getFlagged());
        payload.put("flagReason", session.getFlagReason());
        payload.put("flaggedAt", session.getFlaggedAt());
        return payload;
    }

    private void publishSessionState(ProctoringSession session, String event) {
        Map<String, Object> payload = toSessionPayload(session, event);
        Long assessmentId = session.getAssessment().getAssessmentId();

        messagingTemplate.convertAndSend(
                "/topic/proctoring/session/" + session.getSessionId() + "/status",
                payload
        );
        messagingTemplate.convertAndSend(
                "/topic/proctoring/assessment/" + assessmentId + "/pending",
                payload
        );
        messagingTemplate.convertAndSend(
                "/topic/proctoring/assessment/" + assessmentId + "/live",
                payload
        );
    }

    private Map<String, Object> callAiService(ProctoringSession session, AnalyzeFrameRequest request) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("session_id", session.getSessionId());
        payload.put("student_id", session.getStudent().getUserId());
        payload.put("exam_id", session.getAssessment().getAssessmentId());
        payload.put("frame_base64", request.getFrameBase64());
        payload.put("frame_id", request.getFrameId());
        payload.put("client_timestamp", request.getClientTimestamp());
        payload.put("reference_embedding", session.getReferenceEmbedding());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

        try {
            ResponseEntity<Map> response = restTemplate.exchange(
                aiServiceUrl + "/api/ai/analyze_frame",
                HttpMethod.POST,
                entity,
                Map.class
            );

            if (response.getBody() == null) {
                return Map.of("processing_ms", 0, "violations", List.of());
            }
            return response.getBody();
        } catch (HttpStatusCodeException ex) {
            String body = ex.getResponseBodyAsString();
            if (ex.getStatusCode() == HttpStatus.NOT_FOUND
                && body != null
                && body.contains("Session is not active")) {
                // AI engine likely restarted; re-seed the session and retry once.
                try {
                    startAiSession(session);
                    ResponseEntity<Map> retry = restTemplate.exchange(
                        aiServiceUrl + "/api/ai/analyze_frame",
                        HttpMethod.POST,
                        entity,
                        Map.class
                    );
                    if (retry.getBody() == null) {
                        return Map.of("processing_ms", 0, "violations", List.of());
                    }
                    return retry.getBody();
                } catch (Exception retryEx) {
                    return Map.of(
                        "processing_ms", 0,
                        "violations", List.of(
                            Map.of(
                                "violation", "AI_SERVICE_UNAVAILABLE",
                                "severity", "HIGH",
                                "confidence", 1.0,
                                "details", "AI service unavailable: " + retryEx.getMessage()
                            )
                        )
                    );
                }
            }
            return Map.of(
                "processing_ms", 0,
                "violations", List.of(
                    Map.of(
                        "violation", "AI_SERVICE_UNAVAILABLE",
                        "severity", "HIGH",
                        "confidence", 1.0,
                        "details", "AI service unavailable: " + ex.getMessage()
                    )
                )
            );
        } catch (Exception ex) {
            // Keep exams resilient if AI service is unavailable.
            return Map.of(
                    "processing_ms", 0,
                    "violations", List.of(
                            Map.of(
                                    "violation", "AI_SERVICE_UNAVAILABLE",
                                    "severity", "HIGH",
                                    "confidence", 1.0,
                                    "details", "AI service unavailable: " + ex.getMessage()
                            )
                    )
            );
        }
    }

    private Double toDouble(Object value) {
        if (value == null) return null;
        if (value instanceof Number n) return n.doubleValue();
        try {
            return Double.parseDouble(value.toString());
        } catch (Exception ex) {
            return null;
        }
    }

    private Long toLong(Object value) {
        if (value == null) return 0L;
        if (value instanceof Number n) return n.longValue();
        try {
            return Long.parseLong(value.toString());
        } catch (Exception ex) {
            return 0L;
        }
    }

    private void startAiSession(ProctoringSession session) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", session.getSessionId());
        payload.put("studentId", session.getStudent().getUserId());
        payload.put("assessmentId", session.getAssessment().getAssessmentId());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

        restTemplate.exchange(
                aiServiceUrl + "/api/ai/start_proctoring",
                HttpMethod.POST,
                entity,
                Map.class
        );
    }

    private String generateSessionToken() {
        byte[] bytes = new byte[48];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to hash session token", e);
        }
    }

    private void validateSessionToken(ProctoringSession session, String sessionToken) {
        if (sessionToken == null || sessionToken.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Session token missing");
        }
        String expectedHash = session.getSessionTokenHash();
        if (expectedHash == null || !expectedHash.equals(hashToken(sessionToken))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid session token");
        }
    }
}
