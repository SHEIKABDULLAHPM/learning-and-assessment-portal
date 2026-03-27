<<<<<<< Updated upstream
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
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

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

    @Value("${proctoring.identity-confidence-threshold:0.75}")
    private double identityConfidenceThreshold;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int AI_ANALYZE_MAX_RETRIES = 3;
    private static final long AI_RETRY_BACKOFF_MS = 250;
    private static final long AI_WARNING_COOLDOWN_MS = 30_000;
        private static final Set<ProctoringSession.SessionStatus> ACTIVE_ENFORCEABLE_STATUSES = EnumSet.of(
            ProctoringSession.SessionStatus.PENDING_APPROVAL,
            ProctoringSession.SessionStatus.APPROVED,
            ProctoringSession.SessionStatus.IN_PROGRESS,
            ProctoringSession.SessionStatus.RECONNECTED
        );
        private static final Set<ProctoringSession.SessionStatus> STRICT_MONITORING_STATUSES = EnumSet.of(
            ProctoringSession.SessionStatus.IN_PROGRESS,
            ProctoringSession.SessionStatus.RECONNECTED
        );
        private static final Set<String> SECURITY_TERMINATION_REASONS = Set.of(
            "TAB_SWITCH_DETECTED",
            "WINDOW_BLUR_DETECTED",
            "FULLSCREEN_EXIT_DETECTED",
            "MULTI_TAB_DETECTED",
            "UNLOAD_ATTEMPT_DETECTED",
            "BROWSER_CLOSED",
            "MANUAL_EXIT",
            "INACTIVITY_TIMEOUT",
            "SESSION_LEFT",
            "SCREEN_SHARE_ENDED",
            "SCREEN_TRACK_ENDED"
        );
        private static final Set<String> REJOIN_BLOCK_TERMINATION_REASONS = Set.of(
            "TAB_SWITCH_DETECTED",
            "WINDOW_BLUR_DETECTED",
            "FULLSCREEN_EXIT_DETECTED",
            "MULTI_TAB_DETECTED",
            "UNLOAD_ATTEMPT_DETECTED",
            "BROWSER_CLOSED",
            "MANUAL_EXIT",
            "INACTIVITY_TIMEOUT",
            "SESSION_LEFT",
            "SCREEN_SHARE_ENDED",
            "SCREEN_TRACK_ENDED",
            "AI_VIOLATION_DETECTED",
            "AUDIO_VIOLATION_DETECTED",
            "CLIENT_VIOLATION_REPORTED"
        );
        private static final Set<String> FACULTY_VISIBLE_TERMINATION_REASONS = Set.of(
            "TAB_SWITCH_DETECTED",
            "WINDOW_BLUR_DETECTED",
            "FULLSCREEN_EXIT_DETECTED",
            "MULTI_TAB_DETECTED",
            "UNLOAD_ATTEMPT_DETECTED",
            "BROWSER_CLOSED",
            "MANUAL_EXIT",
            "INACTIVITY_TIMEOUT",
            "SESSION_LEFT",
            "SCREEN_SHARE_ENDED",
            "SCREEN_TRACK_ENDED",
            "AI_VIOLATION_DETECTED",
            "AUDIO_VIOLATION_DETECTED",
            "CLIENT_VIOLATION_REPORTED"
        );
        private static final Set<String> AUTO_TERMINATION_EXCLUDED_VIOLATIONS = Set.of(
            "AI_SERVICE_UNAVAILABLE",
            "WARNING_FACULTY_MESSAGE"
        );
    private final Map<String, Long> aiUnavailableWarningAt = new ConcurrentHashMap<>();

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

        enforceNoRejoinAfterViolationTermination(assessment.getAssessmentId(), student.getUserId());

        terminateAnyActiveStudentSession(assessment.getAssessmentId(), student.getUserId());

        ProctoringSession session = ProctoringSession.builder()
                .sessionId(UUID.randomUUID().toString())
                .assessment(assessment)
                .student(student)
                .referenceEmbedding(request.getReferenceEmbedding())
                .webcamReady(Boolean.TRUE.equals(request.getWebcamReady()))
            .screenReady(Boolean.TRUE.equals(request.getScreenReady()))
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
    public Map<String, Object> getMyActiveSession(Long assessmentId, String studentEmail) {
        User student = findStudentByEmail(studentEmail);
        List<ProctoringSession.SessionStatus> activeStatuses = List.of(
                ProctoringSession.SessionStatus.PENDING_APPROVAL,
                ProctoringSession.SessionStatus.APPROVED,
                ProctoringSession.SessionStatus.IN_PROGRESS,
                ProctoringSession.SessionStatus.RECONNECTED
        );

        Optional<ProctoringSession> session;
        if (assessmentId != null) {
            session = sessionRepository.findByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
                    assessmentId,
                    student.getUserId(),
                    activeStatuses
            );
        } else {
            session = sessionRepository.findByStudent_UserIdOrderByStartedAtDesc(student.getUserId())
                    .stream()
                    .filter(s -> activeStatuses.contains(s.getStatus()))
                    .findFirst();
        }

        return session.map(s -> toSessionPayload(s, "MY_ACTIVE"))
                .orElseGet(HashMap::new);
    }

    @Transactional
    public Map<String, Object> registerFace(String sessionId, RegisterFaceRequest request, String studentEmail) {
        if (request == null || request.getFrameBase64() == null || request.getFrameBase64().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "frameBase64 is required");
        }

        ProctoringSession session = findOwnedSessionForStudent(sessionId, studentEmail);
        session.setReferenceEmbedding(request.getFrameBase64());
        session.setWebcamReady(true);
        session = sessionRepository.save(session);

        startAiSession(session);
        Map<String, Object> aiFaceResult = registerFaceInAi(session.getSessionId(), request.getFrameBase64());

        Double faceConfidence = toDouble(aiFaceResult.get("faceConfidence"));
        Double aiThreshold = toDouble(aiFaceResult.get("confidenceThreshold"));
        double effectiveThreshold = aiThreshold != null ? aiThreshold : identityConfidenceThreshold;
        boolean identityVerified = Boolean.TRUE.equals(aiFaceResult.get("identityVerified"));

        if (faceConfidence != null) {
            identityVerified = identityVerified && faceConfidence >= effectiveThreshold;
        }

        publishSessionState(session, "FACE_REGISTERED");

        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", session.getSessionId());
        payload.put("status", "FACE_REGISTERED");
        payload.put("webcamReady", session.getWebcamReady());
        payload.put("faceConfidence", faceConfidence);
        payload.put("confidenceThreshold", effectiveThreshold);
        payload.put("identityVerified", identityVerified);
        if (!identityVerified) {
            payload.put(
                "message",
                String.format(
                    "Identity verification confidence %.2f is below threshold %.2f. Please retry face capture.",
                    faceConfidence == null ? 0.0 : faceConfidence,
                    effectiveThreshold
                )
            );
        }
        return payload;
    }

    @Transactional
    public Map<String, Object> updateMediaStatus(String sessionId, UpdateMediaStatusRequest request, String studentEmail) {
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "payload is required");
        }

        ProctoringSession session = findOwnedSessionForStudent(sessionId, studentEmail);
        if (request.getWebcamReady() != null) {
            session.setWebcamReady(request.getWebcamReady());
        }
        if (request.getScreenReady() != null) {
            session.setScreenReady(request.getScreenReady());
        }
        if (request.getScreenFrameBase64() != null && !request.getScreenFrameBase64().isBlank()) {
            frameCacheService.cacheScreenFrame(sessionId, request.getScreenFrameBase64());
        }

        String normalizedReason = normalizePolicyReason(request.getReason());
        if (shouldTerminateForSecurityReason(normalizedReason)) {
            session = terminateSessionWithReason(
                    session,
                    normalizedReason,
                    "TERMINATED_SECURITY_POLICY"
            );

            Map<String, Object> payload = new HashMap<>();
            payload.put("sessionId", session.getSessionId());
            payload.put("status", session.getStatus().name());
            payload.put("webcamReady", session.getWebcamReady());
            payload.put("screenReady", session.getScreenReady());
            payload.put("reason", normalizedReason);
            payload.put("terminated", true);
            return payload;
        }

        session = sessionRepository.save(session);
        publishSessionState(session, "MEDIA_UPDATED");

        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", session.getSessionId());
        payload.put("status", session.getStatus().name());
        payload.put("webcamReady", session.getWebcamReady());
        payload.put("screenReady", session.getScreenReady());
        payload.put("reason", request.getReason());
        return payload;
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
                ProctoringSession.SessionStatus.IN_PROGRESS,
                ProctoringSession.SessionStatus.RECONNECTED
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
        if (Boolean.TRUE.equals(aiResponse.get("aiUnavailable"))) {
            String detail = String.valueOf(aiResponse.getOrDefault("aiErrorDetail", "AI service unavailable"));
            publishAiServiceWarning(session, detail);
        }

        List<Map<String, Object>> violationsRaw = objectMapper.convertValue(
                aiResponse.getOrDefault("violations", List.of()),
                new TypeReference<>() {}
        );

        List<ProctoringViolationDto> violationDtos = new ArrayList<>();

        for (Map<String, Object> item : violationsRaw) {
            String violationType = String.valueOf(item.getOrDefault("violation", "UNKNOWN"));
            Object violationTypeObj = item.get("violationType");
            if ((violationType == null || "null".equalsIgnoreCase(violationType)) && violationTypeObj != null) {
                violationType = String.valueOf(violationTypeObj);
            }
            if ("AI_SERVICE_UNAVAILABLE".equalsIgnoreCase(violationType)) {
                continue;
            }
            String severity = String.valueOf(item.getOrDefault("severity", "MEDIUM")).toUpperCase(Locale.ROOT);
            Double confidence = toDouble(item.get("confidence"));
            if (confidence != null) {
                confidence = Math.max(0.0, Math.min(1.0, confidence));
            }
            Object detailsObj = item.get("details");
            String details = detailsObj == null ? "" : String.valueOf(detailsObj);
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
                    .timestamp(violation.getDetectedAt() == null ? LocalDateTime.now() : violation.getDetectedAt())
                    .build());

            applyRiskAndCounters(session, violationType, severity);
        }

        session.setLastFrameAt(LocalDateTime.now());
        enforceImmediateTerminationOnDetectedViolations(session, violationDtos, "AI_VIOLATION_DETECTED");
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
                alertPayload.put("totalWarnings", session.getTotalWarnings());
                alertPayload.put("riskScore", session.getRiskScore());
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
    public AnalyzeFrameResponse analyzeAudio(String sessionId, String sessionToken, AnalyzeAudioRequest request) {
        ProctoringSession session = findAnalyzableSession(sessionId, sessionToken);

        if (request.getAudioBase64() == null || request.getAudioBase64().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "audioBase64 is required");
        }

        Map<String, Object> aiResponse = callAiAudioService(session, request);
        if (Boolean.TRUE.equals(aiResponse.get("aiUnavailable"))) {
            String detail = String.valueOf(aiResponse.getOrDefault("aiErrorDetail", "AI audio service unavailable"));
            publishAiServiceWarning(session, detail);
        }

        List<Map<String, Object>> violationsRaw = objectMapper.convertValue(
                aiResponse.getOrDefault("violations", List.of()),
                new TypeReference<>() {}
        );

        List<ProctoringViolationDto> violationDtos = new ArrayList<>();

        for (Map<String, Object> item : violationsRaw) {
            String violationType = String.valueOf(item.getOrDefault("violation", "UNKNOWN"));
            Object violationTypeObj = item.get("violationType");
            if ((violationType == null || "null".equalsIgnoreCase(violationType)) && violationTypeObj != null) {
                violationType = String.valueOf(violationTypeObj);
            }
            if ("AI_SERVICE_UNAVAILABLE".equalsIgnoreCase(violationType)) {
                continue;
            }

            String severity = String.valueOf(item.getOrDefault("severity", "MEDIUM")).toUpperCase(Locale.ROOT);
            Double confidence = toDouble(item.get("confidence"));
            if (confidence != null) {
                confidence = Math.max(0.0, Math.min(1.0, confidence));
            }

            Object detailsObj = item.get("details");
            String details = detailsObj == null ? "" : String.valueOf(detailsObj);

            ProctoringViolation violation = ProctoringViolation.builder()
                    .session(session)
                    .violationType(violationType)
                    .severity(severity)
                    .confidence(confidence)
                    .details(details)
                    .frameId(request.getChunkId())
                    .build();

            violation = violationRepository.save(violation);

            violationDtos.add(ProctoringViolationDto.builder()
                    .violationType(violation.getViolationType())
                    .severity(violation.getSeverity())
                    .confidence(violation.getConfidence())
                    .details(violation.getDetails())
                    .frameId(violation.getFrameId())
                    .timestamp(violation.getDetectedAt() == null ? LocalDateTime.now() : violation.getDetectedAt())
                    .build());

            applyRiskAndCounters(session, violationType, severity);
        }

        sessionRepository.save(session);
        enforceImmediateTerminationOnDetectedViolations(session, violationDtos, "AUDIO_VIOLATION_DETECTED");

        if (!violationDtos.isEmpty()) {
            Map<String, Object> alertPayload = new HashMap<>();
            alertPayload.put("event", "ALERT");
            alertPayload.put("sessionId", session.getSessionId());
            alertPayload.put("assessmentId", session.getAssessment().getAssessmentId());
            alertPayload.put("studentId", session.getStudent().getUserId());
            alertPayload.put("studentName", session.getStudent().getFullName());
            alertPayload.put("violations", violationDtos);
            alertPayload.put("totalViolations", session.getTotalViolations());
            alertPayload.put("totalWarnings", session.getTotalWarnings());
            alertPayload.put("riskScore", session.getRiskScore());
            alertPayload.put("at", LocalDateTime.now().toString());

            messagingTemplate.convertAndSend(
                    "/topic/proctoring/assessment/" + session.getAssessment().getAssessmentId() + "/alerts",
                    alertPayload
            );
        }
        publishSessionState(session, "AUDIO_ANALYZED");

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
            return terminateSessionByFaculty(sessionId, facultyEmail);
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

        @Transactional
        public EndProctoringSessionResponse terminateSessionByFaculty(String sessionId, String facultyEmail) {
        findFacultyByEmail(facultyEmail);

        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        session.setStatus(ProctoringSession.SessionStatus.TERMINATED);
        session.setEndedAt(LocalDateTime.now());
        session.setSessionTokenHash(null);
        sessionRepository.save(session);
        frameCacheService.removeSession(session.getSessionId());
        publishSessionState(session, "TERMINATED_BY_FACULTY");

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
                .totalWarnings(session.getTotalWarnings())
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

    @Transactional(readOnly = true)
    public Map<String, Object> getAssessmentSummary(Long assessmentId) {
        List<ProctoringSession> sessions = sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(assessmentId);
        List<ProctoringViolation> logs = violationRepository.findBySession_Assessment_AssessmentIdOrderByDetectedAtDesc(assessmentId);

        int totalViolations = 0;
        int totalWarnings = 0;
        double riskSum = 0.0;
        double maxRisk = 0.0;
        Map<String, Integer> statusCounts = new HashMap<>();

        List<Map<String, Object>> candidates = new ArrayList<>();
        for (ProctoringSession session : sessions) {
            int sessionViolations = session.getTotalViolations() == null ? 0 : session.getTotalViolations();
            int sessionWarnings = session.getTotalWarnings() == null ? 0 : session.getTotalWarnings();
            double sessionRisk = session.getRiskScore() == null ? 0.0 : session.getRiskScore();

            totalViolations += sessionViolations;
            totalWarnings += sessionWarnings;
            riskSum += sessionRisk;
            maxRisk = Math.max(maxRisk, sessionRisk);

            String status = session.getStatus() == null ? "UNKNOWN" : session.getStatus().name();
            statusCounts.put(status, statusCounts.getOrDefault(status, 0) + 1);

            Map<String, Object> row = new HashMap<>();
            row.put("sessionId", session.getSessionId());
            row.put("studentId", session.getStudent() == null ? null : session.getStudent().getUserId());
            row.put("studentName", session.getStudent() == null ? "Unknown" : session.getStudent().getFullName());
            row.put("status", status);
            row.put("totalViolations", sessionViolations);
            row.put("totalWarnings", sessionWarnings);
            row.put("riskScore", sessionRisk);
            row.put("startedAt", session.getStartedAt());
            row.put("endedAt", session.getEndedAt());
            row.put("lastHeartbeatAt", session.getLastHeartbeatAt());
            row.put("lastFrameAt", session.getLastFrameAt());
            candidates.add(row);
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("assessmentId", assessmentId);
        payload.put("timestamp", LocalDateTime.now().toString());
        payload.put("candidateCount", sessions.size());
        payload.put("totalEvents", logs.size());
        payload.put("totalViolations", totalViolations);
        payload.put("totalWarnings", totalWarnings);
        payload.put("averageRiskScore", sessions.isEmpty() ? 0.0 : riskSum / sessions.size());
        payload.put("maxRiskScore", maxRisk);
        payload.put("statusCounts", statusCounts);
        payload.put("candidates", candidates);
        return payload;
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
        applyRiskAndCounters(session, violation.getViolationType(), violation.getSeverity());
        sessionRepository.save(session);

        ProctoringViolationDto dto = toDto(violation);
        enforceImmediateTerminationOnDetectedViolations(session, List.of(dto), "CLIENT_VIOLATION_REPORTED");

        Map<String, Object> alertPayload = new HashMap<>();
        alertPayload.put("event", "ALERT");
        alertPayload.put("sessionId", session.getSessionId());
        alertPayload.put("assessmentId", session.getAssessment().getAssessmentId());
        alertPayload.put("studentId", session.getStudent().getUserId());
        alertPayload.put("studentName", session.getStudent().getFullName());
        alertPayload.put("violations", List.of(dto));
        alertPayload.put("totalViolations", session.getTotalViolations());
        alertPayload.put("totalWarnings", session.getTotalWarnings());
        alertPayload.put("riskScore", session.getRiskScore());
        alertPayload.put("at", LocalDateTime.now().toString());
        alertPayload.put("timestamp", LocalDateTime.now().toString());

        messagingTemplate.convertAndSend(
            "/topic/proctoring/assessment/" + session.getAssessment().getAssessmentId() + "/alerts",
            alertPayload
        );
        publishSessionState(session, "VIOLATION_REPORTED");

        return dto;
    }

    // ─── Frame Cache Methods (Faculty Live Feed) ──────────────────────

    public Map<String, String> getLatestWebcamFrame(String sessionId) {
        String frame = frameCacheService.getWebcamFrame(sessionId);
        String screenFrame = frameCacheService.getScreenFrame(sessionId);
        if (frame == null && screenFrame == null) return Map.of();

        Map<String, String> payload = new HashMap<>();
        payload.put("sessionId", sessionId);
        if (frame != null) payload.put("frame", frame);
        if (screenFrame != null) payload.put("screenFrame", screenFrame);
        return payload;
    }

    @Transactional
    public Map<String, Object> warnStudent(String sessionId, String message, String facultyEmail) {
        findFacultyByEmail(facultyEmail);

        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        ProctoringViolation warning = ProctoringViolation.builder()
                .session(session)
                .violationType("WARNING_FACULTY_MESSAGE")
                .severity("LOW")
                .confidence(1.0)
                .details(message)
                .build();
        warning = violationRepository.save(warning);
        applyRiskAndCounters(session, warning.getViolationType(), warning.getSeverity());
        sessionRepository.save(session);
        ProctoringViolationDto warningDto = toDto(warning);

        Map<String, Object> payload = new HashMap<>();
        payload.put("event", "WARNING");
        payload.put("sessionId", session.getSessionId());
        payload.put("message", message);
        payload.put("warning", warningDto);
        payload.put("totalWarnings", session.getTotalWarnings());
        payload.put("totalViolations", session.getTotalViolations());
        payload.put("riskScore", session.getRiskScore());
        payload.put("at", LocalDateTime.now().toString());
        payload.put("timestamp", LocalDateTime.now().toString());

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
        findFacultyByEmail(facultyEmail);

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
                session = terminateSessionWithReason(
                        session,
                        "INACTIVITY_TIMEOUT",
                        "TERMINATED_INACTIVITY_TIMEOUT"
                );

                Map<String, Object> payload = new HashMap<>();
                payload.put("sessionId", session.getSessionId());
                payload.put("status", session.getStatus().name());
                payload.put("lastHeartbeatAt", session.getLastHeartbeatAt());
                payload.put("reconnectedAt", session.getReconnectedAt());
                payload.put("reason", session.getRejectionReason());
                payload.put("clientTimestamp", request != null ? request.getClientTimestamp() : null);
                payload.put("networkState", request != null ? request.getNetworkState() : null);
                payload.put("deviceState", request != null ? request.getDeviceState() : null);
                return payload;
            }
        }

        String normalizedDeviceState = normalizePolicyReason(request != null ? request.getDeviceState() : null);
        if ("INACTIVE".equals(normalizedDeviceState)) {
            session = terminateSessionWithReason(
                    session,
                    "INACTIVITY_TIMEOUT",
                    "TERMINATED_DEVICE_INACTIVE"
            );

            Map<String, Object> payload = new HashMap<>();
            payload.put("sessionId", session.getSessionId());
            payload.put("status", session.getStatus().name());
            payload.put("lastHeartbeatAt", session.getLastHeartbeatAt());
            payload.put("reconnectedAt", session.getReconnectedAt());
            payload.put("reason", session.getRejectionReason());
            payload.put("clientTimestamp", request != null ? request.getClientTimestamp() : null);
            payload.put("networkState", request != null ? request.getNetworkState() : null);
            payload.put("deviceState", request != null ? request.getDeviceState() : null);
            return payload;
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
            existing.setSessionTokenHash(null);
            existing.setRejectionReason("NEW_SESSION_STARTED");
            sessionRepository.save(existing);
            frameCacheService.removeSession(existing.getSessionId());
            publishSessionState(existing, "TERMINATED");
        }
    }

    private void enforceNoRejoinAfterViolationTermination(Long assessmentId, Integer studentId) {
        boolean blocked = sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(assessmentId)
                .stream()
                .filter(s -> Objects.equals(s.getStudent().getUserId(), studentId))
                .anyMatch(s -> s.getStatus() == ProctoringSession.SessionStatus.TERMINATED
                        && REJOIN_BLOCK_TERMINATION_REASONS.contains(normalizePolicyReason(s.getRejectionReason())));

        if (blocked) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Assessment already ended due to violation; rejoin is not allowed"
            );
        }
    }

    private void enforceImmediateTerminationOnDetectedViolations(
            ProctoringSession session,
            List<ProctoringViolationDto> detectedViolations,
            String terminationReason
    ) {
        if (session == null || detectedViolations == null || detectedViolations.isEmpty()) {
            return;
        }

        if (!STRICT_MONITORING_STATUSES.contains(session.getStatus())) {
            return;
        }

        boolean shouldTerminate = detectedViolations.stream()
                .map(v -> normalizePolicyReason(v.getViolationType()))
                .filter(Objects::nonNull)
                .anyMatch(type -> !AUTO_TERMINATION_EXCLUDED_VIOLATIONS.contains(type));

        if (!shouldTerminate) {
            return;
        }

        terminateSessionWithReason(session, terminationReason, "TERMINATED_AI_VIOLATION");
    }

    private boolean shouldTerminateForSecurityReason(String reason) {
        return reason != null && SECURITY_TERMINATION_REASONS.contains(reason);
    }

    private String normalizePolicyReason(String reason) {
        if (reason == null) {
            return null;
        }
        String normalized = reason.trim().toUpperCase(Locale.ROOT)
                .replace('-', '_')
                .replace(' ', '_');
        return normalized.isBlank() ? null : normalized;
    }

    private ProctoringSession terminateSessionWithReason(ProctoringSession session, String reason, String event) {
        if (!ACTIVE_ENFORCEABLE_STATUSES.contains(session.getStatus())) {
            return session;
        }

        String normalizedReason = normalizePolicyReason(reason);
        session.setStatus(ProctoringSession.SessionStatus.TERMINATED);
        session.setEndedAt(LocalDateTime.now());
        session.setSessionTokenHash(null);
        if (normalizedReason != null && !normalizedReason.isBlank()) {
            session.setRejectionReason(normalizedReason);
        }

        appendTerminationReasonViolation(session, normalizedReason);
        session = sessionRepository.save(session);
        frameCacheService.removeSession(session.getSessionId());
        publishSessionState(session, event);
        return session;
    }

    private void appendTerminationReasonViolation(ProctoringSession session, String normalizedReason) {
        if (normalizedReason == null || !FACULTY_VISIBLE_TERMINATION_REASONS.contains(normalizedReason)) {
            return;
        }

        ProctoringViolation violation = ProctoringViolation.builder()
                .session(session)
                .violationType(normalizedReason)
                .severity("HIGH")
                .confidence(1.0)
                .details("Session terminated due to violation: " + normalizedReason)
                .build();

        violationRepository.save(violation);
        applyRiskAndCounters(session, normalizedReason, "HIGH");
    }

    private User findFacultyByEmail(String facultyEmail) {
        if (facultyEmail == null || facultyEmail.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Faculty identity is required");
        }

        User faculty = userRepository.findByEmail(facultyEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Faculty user not found"));

        if (faculty.getRole() != User.Role.FACULTY
                && faculty.getRole() != User.Role.INSTRUCTOR
                && faculty.getRole() != User.Role.ADMIN) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only faculty, instructor, or admin can review session requests"
            );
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
        payload.put("webcamReady", Boolean.TRUE.equals(session.getWebcamReady()));
        payload.put("screenReady", Boolean.TRUE.equals(session.getScreenReady()));
        payload.put("totalViolations", session.getTotalViolations() == null ? 0 : session.getTotalViolations());
        payload.put("totalWarnings", session.getTotalWarnings() == null ? 0 : session.getTotalWarnings());
        payload.put("riskScore", session.getRiskScore() == null ? 0.0 : session.getRiskScore());
        payload.put("startedAt", session.getStartedAt());
        payload.put("approvedAt", session.getApprovedAt());
        payload.put("rejectedAt", session.getRejectedAt());
        payload.put("terminationReason", session.getRejectionReason());
        payload.put("lastFrameAt", session.getLastFrameAt());
        payload.put("lastHeartbeatAt", session.getLastHeartbeatAt());
        payload.put("reconnectedAt", session.getReconnectedAt());
        payload.put("rejectionReason", session.getRejectionReason());
        payload.put("flagged", session.getFlagged());
        payload.put("flagReason", session.getFlagReason());
        payload.put("flaggedAt", session.getFlaggedAt());
        payload.put("timestamp", LocalDateTime.now().toString());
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
        payload.put("sessionId", session.getSessionId());
        payload.put("imageData", request.getFrameBase64());
        payload.put("frameId", request.getFrameId());
        payload.put("clientTimestamp", request.getClientTimestamp());
        payload.put("studentId", session.getStudent().getUserId());
        payload.put("assessmentId", session.getAssessment().getAssessmentId());

        // Backward-compatible aliases for older AI gateway payload formats.
        payload.put("session_id", session.getSessionId());
        payload.put("frame_base64", request.getFrameBase64());
        payload.put("frame_id", request.getFrameId());
        payload.put("client_timestamp", request.getClientTimestamp());
        payload.put("student_id", session.getStudent().getUserId());
        payload.put("exam_id", session.getAssessment().getAssessmentId());
        payload.put("reference_embedding", session.getReferenceEmbedding());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

        Exception lastError = null;
        boolean aiReseeded = false;

        for (int attempt = 1; attempt <= AI_ANALYZE_MAX_RETRIES; attempt++) {
            try {
                ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                        aiServiceUrl + "/api/ai/analyze_frame",
                        HttpMethod.POST,
                        entity,
                        new ParameterizedTypeReference<Map<String, Object>>() {}
                );

                if (response.getBody() == null) {
                    return Map.of("processing_ms", 0, "violations", List.of());
                }
                return response.getBody();
            } catch (HttpStatusCodeException ex) {
                lastError = ex;
                String body = ex.getResponseBodyAsString();

                boolean aiSessionMissing = ex.getStatusCode() == HttpStatus.NOT_FOUND
                        && body != null
                        && body.contains("Session is not active");

                boolean transientError = ex.getStatusCode().is5xxServerError()
                        || ex.getStatusCode() == HttpStatus.TOO_MANY_REQUESTS
                        || aiSessionMissing;

                if (aiSessionMissing && !aiReseeded) {
                    try {
                        startAiSession(session);
                        aiReseeded = true;
                    } catch (Exception ignored) {
                        // Ignore re-seed failures and continue with retries.
                    }
                }

                if (!transientError || attempt == AI_ANALYZE_MAX_RETRIES) {
                    break;
                }
            } catch (Exception ex) {
                lastError = ex;
                if (attempt == AI_ANALYZE_MAX_RETRIES) {
                    break;
                }
            }

            try {
                Thread.sleep(AI_RETRY_BACKOFF_MS * attempt);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            }
        }

        String message = lastError == null ? "AI service unavailable" : lastError.getMessage();
        return Map.of(
                "processing_ms", 0,
                "violations", List.of(),
                "aiUnavailable", true,
                "aiErrorDetail", "AI service unavailable: " + message
        );
    }

    private Map<String, Object> callAiAudioService(ProctoringSession session, AnalyzeAudioRequest request) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", session.getSessionId());
        payload.put("audioData", request.getAudioBase64());
        payload.put("chunkId", request.getChunkId());
        payload.put("clientTimestamp", request.getClientTimestamp());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

        try {
            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                    aiServiceUrl + "/api/ai/analyze_audio",
                    HttpMethod.POST,
                    entity,
                    new ParameterizedTypeReference<Map<String, Object>>() {}
            );
            if (response.getBody() == null) {
                return Map.of("processing_ms", 0, "violations", List.of());
            }
            return response.getBody();
        } catch (Exception ex) {
            return Map.of(
                    "processing_ms", 0,
                    "violations", List.of(),
                    "aiUnavailable", true,
                    "aiErrorDetail", "AI audio service unavailable: " + ex.getMessage()
            );
        }
    }

    private void publishAiServiceWarning(ProctoringSession session, String detail) {
        long now = System.currentTimeMillis();
        String sessionId = session.getSessionId();
        Long lastAt = aiUnavailableWarningAt.get(sessionId);
        if (lastAt != null && (now - lastAt) < AI_WARNING_COOLDOWN_MS) {
            return;
        }
        aiUnavailableWarningAt.put(sessionId, now);

        Map<String, Object> payload = new HashMap<>();
        payload.put("event", "WARNING");
        payload.put("warningType", "AI_SERVICE_UNAVAILABLE");
        payload.put("sessionId", sessionId);
        payload.put("message", "AI verification is reconnecting. Your exam continues normally.");
        payload.put("details", detail);
        payload.put("at", LocalDateTime.now().toString());

        messagingTemplate.convertAndSend(
                "/topic/proctoring/session/" + sessionId + "/status",
                payload
        );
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

    private Map<String, Object> registerFaceInAi(String sessionId, String frameBase64) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", sessionId);
        payload.put("imageData", frameBase64);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                aiServiceUrl + "/api/ai/register_face",
                HttpMethod.POST,
                entity,
            new ParameterizedTypeReference<Map<String, Object>>() {}
        );

        return response.getBody() == null ? Map.of() : response.getBody();
    }

    private ProctoringSession findOwnedSessionForStudent(String sessionId, String studentEmail) {
        User student = findStudentByEmail(studentEmail);
        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        if (session.getStudent() == null || !Objects.equals(session.getStudent().getUserId(), student.getUserId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed to access this session");
        }
        return session;
    }

    private User findStudentByEmail(String studentEmail) {
        if (studentEmail == null || studentEmail.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Student identity is required");
        }

        User student = userRepository.findByEmail(studentEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student user not found"));

        if (student.getRole() != User.Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only students can perform this action");
        }
        return student;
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

    @Transactional
    public void reportConcurrentLoginAttempt(Integer studentId, String ipAddress, String userAgent) {
        if (studentId == null) return;

        List<ProctoringSession.SessionStatus> activeStatuses = List.of(
                ProctoringSession.SessionStatus.APPROVED,
                ProctoringSession.SessionStatus.IN_PROGRESS,
                ProctoringSession.SessionStatus.RECONNECTED
        );

        List<ProctoringSession> activeSessions = sessionRepository
                .findByStudent_UserIdAndStatusInOrderByStartedAtDesc(studentId, activeStatuses);

        if (activeSessions.isEmpty()) return;

        for (ProctoringSession session : activeSessions) {
            String details = String.format(
                    "Concurrent login attempt detected during proctored exam. ip=%s, userAgent=%s",
                    ipAddress == null ? "unknown" : ipAddress,
                    userAgent == null ? "unknown" : userAgent
            );

            ProctoringViolation violation = ProctoringViolation.builder()
                    .session(session)
                    .violationType("CONCURRENT_LOGIN_ATTEMPT")
                    .severity("HIGH")
                    .confidence(1.0)
                    .details(details)
                    .build();

            violation = violationRepository.save(violation);

            session.setTotalViolations(session.getTotalViolations() + 1);
            applyRiskAndCounters(session, violation.getViolationType(), violation.getSeverity());
            sessionRepository.save(session);

            ProctoringViolationDto dto = toDto(violation);

            Map<String, Object> alertPayload = new HashMap<>();
            alertPayload.put("event", "ALERT");
            alertPayload.put("sessionId", session.getSessionId());
            alertPayload.put("assessmentId", session.getAssessment().getAssessmentId());
            alertPayload.put("studentId", session.getStudent().getUserId());
            alertPayload.put("studentName", session.getStudent().getFullName());
            alertPayload.put("violations", List.of(dto));
            alertPayload.put("totalViolations", session.getTotalViolations());
            alertPayload.put("totalWarnings", session.getTotalWarnings());
            alertPayload.put("riskScore", session.getRiskScore());
            alertPayload.put("at", LocalDateTime.now().toString());

            messagingTemplate.convertAndSend(
                    "/topic/proctoring/assessment/" + session.getAssessment().getAssessmentId() + "/alerts",
                    alertPayload
            );
            publishSessionState(session, "CONCURRENT_LOGIN_ATTEMPT");
        }
    }

    private void applyRiskAndCounters(ProctoringSession session, String violationType, String severity) {
        String type = violationType == null ? "UNKNOWN" : violationType.trim().toUpperCase(Locale.ROOT);
        String level = severity == null ? "MEDIUM" : severity.trim().toUpperCase(Locale.ROOT);

        if ("AI_SERVICE_UNAVAILABLE".equals(type)) {
            return;
        }

        boolean warning = isWarningEvent(type, level);

        if (warning) {
            session.setTotalWarnings((session.getTotalWarnings() == null ? 0 : session.getTotalWarnings()) + 1);
        } else {
            session.setTotalViolations((session.getTotalViolations() == null ? 0 : session.getTotalViolations()) + 1);
        }

        double currentRisk = session.getRiskScore() == null ? 0.0 : session.getRiskScore();
        double delta = calculateRiskDelta(type, level, warning);
        session.setRiskScore(Math.min(100.0, currentRisk + delta));
    }

    private boolean isWarningEvent(String violationType, String severity) {
        if (violationType != null && violationType.startsWith("WARNING_")) {
            return true;
        }
        return "LOW".equalsIgnoreCase(severity);
    }

    private double calculateRiskDelta(String violationType, String severity, boolean warning) {
        if (warning) {
            return 2.0;
        }

        if ("CRITICAL".equals(severity)) {
            return 30.0;
        }
        if ("HIGH".equals(severity)) {
            return 18.0;
        }

        if (violationType.contains("MULTIPLE") || violationType.contains("PHONE")) {
            return 14.0;
        }
        if (violationType.contains("BOOK") || violationType.contains("DEVICE") || violationType.contains("OBJECT")) {
            return 12.0;
        }
        if (violationType.contains("SUSPICIOUS_BEHAVIOR")) {
            return 16.0;
        }
        if (violationType.contains("SPEAKER") || violationType.contains("VOICE") || violationType.contains("NOISE")) {
            return 10.0;
        }
        if (violationType.contains("TAB") || violationType.contains("FULLSCREEN") || violationType.contains("WINDOW_BLUR")) {
            return 10.0;
        }
        if (violationType.contains("DEVTOOLS") || violationType.contains("RECORDING")) {
            return 12.0;
        }
        return 8.0;
    }
}
=======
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
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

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

    @Value("${proctoring.identity-confidence-threshold:0.75}")
    private double identityConfidenceThreshold;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int AI_ANALYZE_MAX_RETRIES = 3;
    private static final long AI_RETRY_BACKOFF_MS = 250;
    private static final long AI_WARNING_COOLDOWN_MS = 30_000;
        private static final Set<ProctoringSession.SessionStatus> ACTIVE_ENFORCEABLE_STATUSES = EnumSet.of(
            ProctoringSession.SessionStatus.PENDING_APPROVAL,
            ProctoringSession.SessionStatus.APPROVED,
            ProctoringSession.SessionStatus.IN_PROGRESS,
            ProctoringSession.SessionStatus.RECONNECTED
        );
        private static final Set<ProctoringSession.SessionStatus> STRICT_MONITORING_STATUSES = EnumSet.of(
            ProctoringSession.SessionStatus.IN_PROGRESS,
            ProctoringSession.SessionStatus.RECONNECTED
        );
        private static final Set<String> SECURITY_TERMINATION_REASONS = Set.of(
            "TAB_SWITCH_DETECTED",
            "WINDOW_BLUR_DETECTED",
            "FULLSCREEN_EXIT_DETECTED",
            "MULTI_TAB_DETECTED",
            "UNLOAD_ATTEMPT_DETECTED",
            "BROWSER_CLOSED",
            "MANUAL_EXIT",
            "INACTIVITY_TIMEOUT",
            "SESSION_LEFT",
            "SCREEN_SHARE_ENDED",
            "SCREEN_TRACK_ENDED"
        );
        private static final Set<String> REJOIN_BLOCK_TERMINATION_REASONS = Set.of(
            "TAB_SWITCH_DETECTED",
            "WINDOW_BLUR_DETECTED",
            "FULLSCREEN_EXIT_DETECTED",
            "MULTI_TAB_DETECTED",
            "UNLOAD_ATTEMPT_DETECTED",
            "BROWSER_CLOSED",
            "MANUAL_EXIT",
            "INACTIVITY_TIMEOUT",
            "SESSION_LEFT",
            "SCREEN_SHARE_ENDED",
            "SCREEN_TRACK_ENDED",
            "AI_VIOLATION_DETECTED",
            "AUDIO_VIOLATION_DETECTED",
            "CLIENT_VIOLATION_REPORTED"
        );
        private static final Set<String> FACULTY_VISIBLE_TERMINATION_REASONS = Set.of(
            "TAB_SWITCH_DETECTED",
            "WINDOW_BLUR_DETECTED",
            "FULLSCREEN_EXIT_DETECTED",
            "MULTI_TAB_DETECTED",
            "UNLOAD_ATTEMPT_DETECTED",
            "BROWSER_CLOSED",
            "MANUAL_EXIT",
            "INACTIVITY_TIMEOUT",
            "SESSION_LEFT",
            "SCREEN_SHARE_ENDED",
            "SCREEN_TRACK_ENDED",
            "AI_VIOLATION_DETECTED",
            "AUDIO_VIOLATION_DETECTED",
            "CLIENT_VIOLATION_REPORTED"
        );
        private static final Set<String> AUTO_TERMINATION_EXCLUDED_VIOLATIONS = Set.of(
            "AI_SERVICE_UNAVAILABLE",
            "WARNING_FACULTY_MESSAGE"
        );
    private final Map<String, Long> aiUnavailableWarningAt = new ConcurrentHashMap<>();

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

        enforceNoRejoinAfterViolationTermination(assessment.getAssessmentId(), student.getUserId());

        terminateAnyActiveStudentSession(assessment.getAssessmentId(), student.getUserId());

        ProctoringSession session = ProctoringSession.builder()
                .sessionId(UUID.randomUUID().toString())
                .assessment(assessment)
                .student(student)
                .referenceEmbedding(request.getReferenceEmbedding())
                .webcamReady(Boolean.TRUE.equals(request.getWebcamReady()))
            .screenReady(Boolean.TRUE.equals(request.getScreenReady()))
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
    public Map<String, Object> getMyActiveSession(Long assessmentId, String studentEmail) {
        User student = findStudentByEmail(studentEmail);
        List<ProctoringSession.SessionStatus> activeStatuses = List.of(
                ProctoringSession.SessionStatus.PENDING_APPROVAL,
                ProctoringSession.SessionStatus.APPROVED,
                ProctoringSession.SessionStatus.IN_PROGRESS,
                ProctoringSession.SessionStatus.RECONNECTED
        );

        Optional<ProctoringSession> session;
        if (assessmentId != null) {
            session = sessionRepository.findByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
                    assessmentId,
                    student.getUserId(),
                    activeStatuses
            );
        } else {
            session = sessionRepository.findByStudent_UserIdOrderByStartedAtDesc(student.getUserId())
                    .stream()
                    .filter(s -> activeStatuses.contains(s.getStatus()))
                    .findFirst();
        }

        return session.map(s -> toSessionPayload(s, "MY_ACTIVE"))
                .orElseGet(HashMap::new);
    }

    @Transactional
    public Map<String, Object> registerFace(String sessionId, RegisterFaceRequest request, String studentEmail) {
        if (request == null || request.getFrameBase64() == null || request.getFrameBase64().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "frameBase64 is required");
        }

        ProctoringSession session = findOwnedSessionForStudent(sessionId, studentEmail);
        session.setReferenceEmbedding(request.getFrameBase64());
        session.setWebcamReady(true);
        session = sessionRepository.save(session);

        startAiSession(session);
        Map<String, Object> aiFaceResult = registerFaceInAi(session.getSessionId(), request.getFrameBase64());

        Double faceConfidence = toDouble(aiFaceResult.get("faceConfidence"));
        Double aiThreshold = toDouble(aiFaceResult.get("confidenceThreshold"));
        double effectiveThreshold = aiThreshold != null ? aiThreshold : identityConfidenceThreshold;
        boolean identityVerified = Boolean.TRUE.equals(aiFaceResult.get("identityVerified"));

        if (faceConfidence != null) {
            identityVerified = identityVerified && faceConfidence >= effectiveThreshold;
        }

        publishSessionState(session, "FACE_REGISTERED");

        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", session.getSessionId());
        payload.put("status", "FACE_REGISTERED");
        payload.put("webcamReady", session.getWebcamReady());
        payload.put("faceConfidence", faceConfidence);
        payload.put("confidenceThreshold", effectiveThreshold);
        payload.put("identityVerified", identityVerified);
        if (!identityVerified) {
            payload.put(
                "message",
                String.format(
                    "Identity verification confidence %.2f is below threshold %.2f. Please retry face capture.",
                    faceConfidence == null ? 0.0 : faceConfidence,
                    effectiveThreshold
                )
            );
        }
        return payload;
    }

    @Transactional
    public Map<String, Object> updateMediaStatus(String sessionId, UpdateMediaStatusRequest request, String studentEmail) {
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "payload is required");
        }

        ProctoringSession session = findOwnedSessionForStudent(sessionId, studentEmail);
        if (request.getWebcamReady() != null) {
            session.setWebcamReady(request.getWebcamReady());
        }
        if (request.getScreenReady() != null) {
            session.setScreenReady(request.getScreenReady());
        }
        if (request.getScreenFrameBase64() != null && !request.getScreenFrameBase64().isBlank()) {
            frameCacheService.cacheScreenFrame(sessionId, request.getScreenFrameBase64());
        }

        String normalizedReason = normalizePolicyReason(request.getReason());
        if (shouldTerminateForSecurityReason(normalizedReason)) {
            session = terminateSessionWithReason(
                    session,
                    normalizedReason,
                    "TERMINATED_SECURITY_POLICY"
            );

            Map<String, Object> payload = new HashMap<>();
            payload.put("sessionId", session.getSessionId());
            payload.put("status", session.getStatus().name());
            payload.put("webcamReady", session.getWebcamReady());
            payload.put("screenReady", session.getScreenReady());
            payload.put("reason", normalizedReason);
            payload.put("terminated", true);
            return payload;
        }

        session = sessionRepository.save(session);
        publishSessionState(session, "MEDIA_UPDATED");

        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", session.getSessionId());
        payload.put("status", session.getStatus().name());
        payload.put("webcamReady", session.getWebcamReady());
        payload.put("screenReady", session.getScreenReady());
        payload.put("reason", request.getReason());
        return payload;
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
                ProctoringSession.SessionStatus.IN_PROGRESS,
                ProctoringSession.SessionStatus.RECONNECTED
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
        if (Boolean.TRUE.equals(aiResponse.get("aiUnavailable"))) {
            String detail = String.valueOf(aiResponse.getOrDefault("aiErrorDetail", "AI service unavailable"));
            publishAiServiceWarning(session, detail);
        }

        List<Map<String, Object>> violationsRaw = objectMapper.convertValue(
                aiResponse.getOrDefault("violations", List.of()),
                new TypeReference<>() {}
        );

        List<ProctoringViolationDto> violationDtos = new ArrayList<>();

        for (Map<String, Object> item : violationsRaw) {
            String violationType = String.valueOf(item.getOrDefault("violation", "UNKNOWN"));
            Object violationTypeObj = item.get("violationType");
            if ((violationType == null || "null".equalsIgnoreCase(violationType)) && violationTypeObj != null) {
                violationType = String.valueOf(violationTypeObj);
            }
            if ("AI_SERVICE_UNAVAILABLE".equalsIgnoreCase(violationType)) {
                continue;
            }
            String severity = String.valueOf(item.getOrDefault("severity", "MEDIUM")).toUpperCase(Locale.ROOT);
            Double confidence = toDouble(item.get("confidence"));
            if (confidence != null) {
                confidence = Math.max(0.0, Math.min(1.0, confidence));
            }
            Object detailsObj = item.get("details");
            String details = detailsObj == null ? "" : String.valueOf(detailsObj);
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
                    .timestamp(violation.getDetectedAt() == null ? LocalDateTime.now() : violation.getDetectedAt())
                    .build());

            applyRiskAndCounters(session, violationType, severity);
        }

        session.setLastFrameAt(LocalDateTime.now());
        enforceImmediateTerminationOnDetectedViolations(session, violationDtos, "AI_VIOLATION_DETECTED");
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
                alertPayload.put("totalWarnings", session.getTotalWarnings());
                alertPayload.put("riskScore", session.getRiskScore());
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
    public AnalyzeFrameResponse analyzeAudio(String sessionId, String sessionToken, AnalyzeAudioRequest request) {
        ProctoringSession session = findAnalyzableSession(sessionId, sessionToken);

        if (request.getAudioBase64() == null || request.getAudioBase64().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "audioBase64 is required");
        }

        Map<String, Object> aiResponse = callAiAudioService(session, request);
        if (Boolean.TRUE.equals(aiResponse.get("aiUnavailable"))) {
            String detail = String.valueOf(aiResponse.getOrDefault("aiErrorDetail", "AI audio service unavailable"));
            publishAiServiceWarning(session, detail);
        }

        List<Map<String, Object>> violationsRaw = objectMapper.convertValue(
                aiResponse.getOrDefault("violations", List.of()),
                new TypeReference<>() {}
        );

        List<ProctoringViolationDto> violationDtos = new ArrayList<>();

        for (Map<String, Object> item : violationsRaw) {
            String violationType = String.valueOf(item.getOrDefault("violation", "UNKNOWN"));
            Object violationTypeObj = item.get("violationType");
            if ((violationType == null || "null".equalsIgnoreCase(violationType)) && violationTypeObj != null) {
                violationType = String.valueOf(violationTypeObj);
            }
            if ("AI_SERVICE_UNAVAILABLE".equalsIgnoreCase(violationType)) {
                continue;
            }

            String severity = String.valueOf(item.getOrDefault("severity", "MEDIUM")).toUpperCase(Locale.ROOT);
            Double confidence = toDouble(item.get("confidence"));
            if (confidence != null) {
                confidence = Math.max(0.0, Math.min(1.0, confidence));
            }

            Object detailsObj = item.get("details");
            String details = detailsObj == null ? "" : String.valueOf(detailsObj);

            ProctoringViolation violation = ProctoringViolation.builder()
                    .session(session)
                    .violationType(violationType)
                    .severity(severity)
                    .confidence(confidence)
                    .details(details)
                    .frameId(request.getChunkId())
                    .build();

            violation = violationRepository.save(violation);

            violationDtos.add(ProctoringViolationDto.builder()
                    .violationType(violation.getViolationType())
                    .severity(violation.getSeverity())
                    .confidence(violation.getConfidence())
                    .details(violation.getDetails())
                    .frameId(violation.getFrameId())
                    .timestamp(violation.getDetectedAt() == null ? LocalDateTime.now() : violation.getDetectedAt())
                    .build());

            applyRiskAndCounters(session, violationType, severity);
        }

        sessionRepository.save(session);
        enforceImmediateTerminationOnDetectedViolations(session, violationDtos, "AUDIO_VIOLATION_DETECTED");

        if (!violationDtos.isEmpty()) {
            Map<String, Object> alertPayload = new HashMap<>();
            alertPayload.put("event", "ALERT");
            alertPayload.put("sessionId", session.getSessionId());
            alertPayload.put("assessmentId", session.getAssessment().getAssessmentId());
            alertPayload.put("studentId", session.getStudent().getUserId());
            alertPayload.put("studentName", session.getStudent().getFullName());
            alertPayload.put("violations", violationDtos);
            alertPayload.put("totalViolations", session.getTotalViolations());
            alertPayload.put("totalWarnings", session.getTotalWarnings());
            alertPayload.put("riskScore", session.getRiskScore());
            alertPayload.put("at", LocalDateTime.now().toString());

            messagingTemplate.convertAndSend(
                    "/topic/proctoring/assessment/" + session.getAssessment().getAssessmentId() + "/alerts",
                    alertPayload
            );
        }
        publishSessionState(session, "AUDIO_ANALYZED");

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
            return terminateSessionByFaculty(sessionId, facultyEmail);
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

        @Transactional
        public EndProctoringSessionResponse terminateSessionByFaculty(String sessionId, String facultyEmail) {
        findFacultyByEmail(facultyEmail);

        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        session.setStatus(ProctoringSession.SessionStatus.TERMINATED);
        session.setEndedAt(LocalDateTime.now());
        session.setSessionTokenHash(null);
        sessionRepository.save(session);
        frameCacheService.removeSession(session.getSessionId());
        publishSessionState(session, "TERMINATED_BY_FACULTY");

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
                .totalWarnings(session.getTotalWarnings())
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

    @Transactional(readOnly = true)
    public Map<String, Object> getAssessmentSummary(Long assessmentId) {
        List<ProctoringSession> sessions = sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(assessmentId);
        List<ProctoringViolation> logs = violationRepository.findBySession_Assessment_AssessmentIdOrderByDetectedAtDesc(assessmentId);

        int totalViolations = 0;
        int totalWarnings = 0;
        double riskSum = 0.0;
        double maxRisk = 0.0;
        Map<String, Integer> statusCounts = new HashMap<>();

        List<Map<String, Object>> candidates = new ArrayList<>();
        for (ProctoringSession session : sessions) {
            int sessionViolations = session.getTotalViolations() == null ? 0 : session.getTotalViolations();
            int sessionWarnings = session.getTotalWarnings() == null ? 0 : session.getTotalWarnings();
            double sessionRisk = session.getRiskScore() == null ? 0.0 : session.getRiskScore();

            totalViolations += sessionViolations;
            totalWarnings += sessionWarnings;
            riskSum += sessionRisk;
            maxRisk = Math.max(maxRisk, sessionRisk);

            String status = session.getStatus() == null ? "UNKNOWN" : session.getStatus().name();
            statusCounts.put(status, statusCounts.getOrDefault(status, 0) + 1);

            Map<String, Object> row = new HashMap<>();
            row.put("sessionId", session.getSessionId());
            row.put("studentId", session.getStudent() == null ? null : session.getStudent().getUserId());
            row.put("studentName", session.getStudent() == null ? "Unknown" : session.getStudent().getFullName());
            row.put("status", status);
            row.put("totalViolations", sessionViolations);
            row.put("totalWarnings", sessionWarnings);
            row.put("riskScore", sessionRisk);
            row.put("startedAt", session.getStartedAt());
            row.put("endedAt", session.getEndedAt());
            row.put("lastHeartbeatAt", session.getLastHeartbeatAt());
            row.put("lastFrameAt", session.getLastFrameAt());
            candidates.add(row);
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("assessmentId", assessmentId);
        payload.put("timestamp", LocalDateTime.now().toString());
        payload.put("candidateCount", sessions.size());
        payload.put("totalEvents", logs.size());
        payload.put("totalViolations", totalViolations);
        payload.put("totalWarnings", totalWarnings);
        payload.put("averageRiskScore", sessions.isEmpty() ? 0.0 : riskSum / sessions.size());
        payload.put("maxRiskScore", maxRisk);
        payload.put("statusCounts", statusCounts);
        payload.put("candidates", candidates);
        return payload;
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
        applyRiskAndCounters(session, violation.getViolationType(), violation.getSeverity());
        sessionRepository.save(session);

        ProctoringViolationDto dto = toDto(violation);
        enforceImmediateTerminationOnDetectedViolations(session, List.of(dto), "CLIENT_VIOLATION_REPORTED");

        Map<String, Object> alertPayload = new HashMap<>();
        alertPayload.put("event", "ALERT");
        alertPayload.put("sessionId", session.getSessionId());
        alertPayload.put("assessmentId", session.getAssessment().getAssessmentId());
        alertPayload.put("studentId", session.getStudent().getUserId());
        alertPayload.put("studentName", session.getStudent().getFullName());
        alertPayload.put("violations", List.of(dto));
        alertPayload.put("totalViolations", session.getTotalViolations());
        alertPayload.put("totalWarnings", session.getTotalWarnings());
        alertPayload.put("riskScore", session.getRiskScore());
        alertPayload.put("at", LocalDateTime.now().toString());
        alertPayload.put("timestamp", LocalDateTime.now().toString());

        messagingTemplate.convertAndSend(
            "/topic/proctoring/assessment/" + session.getAssessment().getAssessmentId() + "/alerts",
            alertPayload
        );
        publishSessionState(session, "VIOLATION_REPORTED");

        return dto;
    }

    // ─── Frame Cache Methods (Faculty Live Feed) ──────────────────────

    public Map<String, String> getLatestWebcamFrame(String sessionId) {
        String frame = frameCacheService.getWebcamFrame(sessionId);
        String screenFrame = frameCacheService.getScreenFrame(sessionId);
        if (frame == null && screenFrame == null) return Map.of();

        Map<String, String> payload = new HashMap<>();
        payload.put("sessionId", sessionId);
        if (frame != null) payload.put("frame", frame);
        if (screenFrame != null) payload.put("screenFrame", screenFrame);
        return payload;
    }

    @Transactional
    public Map<String, Object> warnStudent(String sessionId, String message, String facultyEmail) {
        findFacultyByEmail(facultyEmail);

        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        ProctoringViolation warning = ProctoringViolation.builder()
                .session(session)
                .violationType("WARNING_FACULTY_MESSAGE")
                .severity("LOW")
                .confidence(1.0)
                .details(message)
                .build();
        warning = violationRepository.save(warning);
        applyRiskAndCounters(session, warning.getViolationType(), warning.getSeverity());
        sessionRepository.save(session);
        ProctoringViolationDto warningDto = toDto(warning);

        Map<String, Object> payload = new HashMap<>();
        payload.put("event", "WARNING");
        payload.put("sessionId", session.getSessionId());
        payload.put("message", message);
        payload.put("warning", warningDto);
        payload.put("totalWarnings", session.getTotalWarnings());
        payload.put("totalViolations", session.getTotalViolations());
        payload.put("riskScore", session.getRiskScore());
        payload.put("at", LocalDateTime.now().toString());
        payload.put("timestamp", LocalDateTime.now().toString());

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
        findFacultyByEmail(facultyEmail);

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
                session = terminateSessionWithReason(
                        session,
                        "INACTIVITY_TIMEOUT",
                        "TERMINATED_INACTIVITY_TIMEOUT"
                );

                Map<String, Object> payload = new HashMap<>();
                payload.put("sessionId", session.getSessionId());
                payload.put("status", session.getStatus().name());
                payload.put("lastHeartbeatAt", session.getLastHeartbeatAt());
                payload.put("reconnectedAt", session.getReconnectedAt());
                payload.put("reason", session.getRejectionReason());
                payload.put("clientTimestamp", request != null ? request.getClientTimestamp() : null);
                payload.put("networkState", request != null ? request.getNetworkState() : null);
                payload.put("deviceState", request != null ? request.getDeviceState() : null);
                return payload;
            }
        }

        String normalizedDeviceState = normalizePolicyReason(request != null ? request.getDeviceState() : null);
        if ("INACTIVE".equals(normalizedDeviceState)) {
            session = terminateSessionWithReason(
                    session,
                    "INACTIVITY_TIMEOUT",
                    "TERMINATED_DEVICE_INACTIVE"
            );

            Map<String, Object> payload = new HashMap<>();
            payload.put("sessionId", session.getSessionId());
            payload.put("status", session.getStatus().name());
            payload.put("lastHeartbeatAt", session.getLastHeartbeatAt());
            payload.put("reconnectedAt", session.getReconnectedAt());
            payload.put("reason", session.getRejectionReason());
            payload.put("clientTimestamp", request != null ? request.getClientTimestamp() : null);
            payload.put("networkState", request != null ? request.getNetworkState() : null);
            payload.put("deviceState", request != null ? request.getDeviceState() : null);
            return payload;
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
            existing.setSessionTokenHash(null);
            existing.setRejectionReason("NEW_SESSION_STARTED");
            sessionRepository.save(existing);
            frameCacheService.removeSession(existing.getSessionId());
            publishSessionState(existing, "TERMINATED");
        }
    }

    private void enforceNoRejoinAfterViolationTermination(Long assessmentId, Integer studentId) {
        boolean blocked = sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(assessmentId)
                .stream()
                .filter(s -> Objects.equals(s.getStudent().getUserId(), studentId))
                .anyMatch(s -> s.getStatus() == ProctoringSession.SessionStatus.TERMINATED
                        && REJOIN_BLOCK_TERMINATION_REASONS.contains(normalizePolicyReason(s.getRejectionReason())));

        if (blocked) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Assessment already ended due to violation; rejoin is not allowed"
            );
        }
    }

    private void enforceImmediateTerminationOnDetectedViolations(
            ProctoringSession session,
            List<ProctoringViolationDto> detectedViolations,
            String terminationReason
    ) {
        if (session == null || detectedViolations == null || detectedViolations.isEmpty()) {
            return;
        }

        if (!STRICT_MONITORING_STATUSES.contains(session.getStatus())) {
            return;
        }

        boolean shouldTerminate = detectedViolations.stream()
                .map(v -> normalizePolicyReason(v.getViolationType()))
                .filter(Objects::nonNull)
                .anyMatch(type -> !AUTO_TERMINATION_EXCLUDED_VIOLATIONS.contains(type));

        if (!shouldTerminate) {
            return;
        }

        terminateSessionWithReason(session, terminationReason, "TERMINATED_AI_VIOLATION");
    }

    private boolean shouldTerminateForSecurityReason(String reason) {
        return reason != null && SECURITY_TERMINATION_REASONS.contains(reason);
    }

    private String normalizePolicyReason(String reason) {
        if (reason == null) {
            return null;
        }
        String normalized = reason.trim().toUpperCase(Locale.ROOT)
                .replace('-', '_')
                .replace(' ', '_');
        return normalized.isBlank() ? null : normalized;
    }

    private ProctoringSession terminateSessionWithReason(ProctoringSession session, String reason, String event) {
        if (!ACTIVE_ENFORCEABLE_STATUSES.contains(session.getStatus())) {
            return session;
        }

        String normalizedReason = normalizePolicyReason(reason);
        session.setStatus(ProctoringSession.SessionStatus.TERMINATED);
        session.setEndedAt(LocalDateTime.now());
        session.setSessionTokenHash(null);
        if (normalizedReason != null && !normalizedReason.isBlank()) {
            session.setRejectionReason(normalizedReason);
        }

        appendTerminationReasonViolation(session, normalizedReason);
        session = sessionRepository.save(session);
        frameCacheService.removeSession(session.getSessionId());
        publishSessionState(session, event);
        return session;
    }

    private void appendTerminationReasonViolation(ProctoringSession session, String normalizedReason) {
        if (normalizedReason == null || !FACULTY_VISIBLE_TERMINATION_REASONS.contains(normalizedReason)) {
            return;
        }

        ProctoringViolation violation = ProctoringViolation.builder()
                .session(session)
                .violationType(normalizedReason)
                .severity("HIGH")
                .confidence(1.0)
                .details("Session terminated due to violation: " + normalizedReason)
                .build();

        violationRepository.save(violation);
        applyRiskAndCounters(session, normalizedReason, "HIGH");
    }

    private User findFacultyByEmail(String facultyEmail) {
        if (facultyEmail == null || facultyEmail.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Faculty identity is required");
        }

        User faculty = userRepository.findByEmail(facultyEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Faculty user not found"));

        if (faculty.getRole() != User.Role.FACULTY
                && faculty.getRole() != User.Role.INSTRUCTOR
                && faculty.getRole() != User.Role.ADMIN) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only faculty, instructor, or admin can review session requests"
            );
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
        payload.put("webcamReady", Boolean.TRUE.equals(session.getWebcamReady()));
        payload.put("screenReady", Boolean.TRUE.equals(session.getScreenReady()));
        payload.put("totalViolations", session.getTotalViolations() == null ? 0 : session.getTotalViolations());
        payload.put("totalWarnings", session.getTotalWarnings() == null ? 0 : session.getTotalWarnings());
        payload.put("riskScore", session.getRiskScore() == null ? 0.0 : session.getRiskScore());
        payload.put("startedAt", session.getStartedAt());
        payload.put("approvedAt", session.getApprovedAt());
        payload.put("rejectedAt", session.getRejectedAt());
        payload.put("terminationReason", session.getRejectionReason());
        payload.put("lastFrameAt", session.getLastFrameAt());
        payload.put("lastHeartbeatAt", session.getLastHeartbeatAt());
        payload.put("reconnectedAt", session.getReconnectedAt());
        payload.put("rejectionReason", session.getRejectionReason());
        payload.put("flagged", session.getFlagged());
        payload.put("flagReason", session.getFlagReason());
        payload.put("flaggedAt", session.getFlaggedAt());
        payload.put("timestamp", LocalDateTime.now().toString());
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
        payload.put("sessionId", session.getSessionId());
        payload.put("imageData", request.getFrameBase64());
        payload.put("frameId", request.getFrameId());
        payload.put("clientTimestamp", request.getClientTimestamp());
        payload.put("studentId", session.getStudent().getUserId());
        payload.put("assessmentId", session.getAssessment().getAssessmentId());

        // Backward-compatible aliases for older AI gateway payload formats.
        payload.put("session_id", session.getSessionId());
        payload.put("frame_base64", request.getFrameBase64());
        payload.put("frame_id", request.getFrameId());
        payload.put("client_timestamp", request.getClientTimestamp());
        payload.put("student_id", session.getStudent().getUserId());
        payload.put("exam_id", session.getAssessment().getAssessmentId());
        payload.put("reference_embedding", session.getReferenceEmbedding());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

        Exception lastError = null;
        boolean aiReseeded = false;

        for (int attempt = 1; attempt <= AI_ANALYZE_MAX_RETRIES; attempt++) {
            try {
                ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                        aiServiceUrl + "/api/ai/analyze_frame",
                        HttpMethod.POST,
                        entity,
                        new ParameterizedTypeReference<Map<String, Object>>() {}
                );

                if (response.getBody() == null) {
                    return Map.of("processing_ms", 0, "violations", List.of());
                }
                return response.getBody();
            } catch (HttpStatusCodeException ex) {
                lastError = ex;
                String body = ex.getResponseBodyAsString();

                boolean aiSessionMissing = ex.getStatusCode() == HttpStatus.NOT_FOUND
                        && body != null
                        && body.contains("Session is not active");

                boolean transientError = ex.getStatusCode().is5xxServerError()
                        || ex.getStatusCode() == HttpStatus.TOO_MANY_REQUESTS
                        || aiSessionMissing;

                if (aiSessionMissing && !aiReseeded) {
                    try {
                        startAiSession(session);
                        aiReseeded = true;
                    } catch (Exception ignored) {
                        // Ignore re-seed failures and continue with retries.
                    }
                }

                if (!transientError || attempt == AI_ANALYZE_MAX_RETRIES) {
                    break;
                }
            } catch (Exception ex) {
                lastError = ex;
                if (attempt == AI_ANALYZE_MAX_RETRIES) {
                    break;
                }
            }

            try {
                Thread.sleep(AI_RETRY_BACKOFF_MS * attempt);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            }
        }

        String message = lastError == null ? "AI service unavailable" : lastError.getMessage();
        return Map.of(
                "processing_ms", 0,
                "violations", List.of(),
                "aiUnavailable", true,
                "aiErrorDetail", "AI service unavailable: " + message
        );
    }

    private Map<String, Object> callAiAudioService(ProctoringSession session, AnalyzeAudioRequest request) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", session.getSessionId());
        payload.put("audioData", request.getAudioBase64());
        payload.put("chunkId", request.getChunkId());
        payload.put("clientTimestamp", request.getClientTimestamp());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

        try {
            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                    aiServiceUrl + "/api/ai/analyze_audio",
                    HttpMethod.POST,
                    entity,
                    new ParameterizedTypeReference<Map<String, Object>>() {}
            );
            if (response.getBody() == null) {
                return Map.of("processing_ms", 0, "violations", List.of());
            }
            return response.getBody();
        } catch (Exception ex) {
            return Map.of(
                    "processing_ms", 0,
                    "violations", List.of(),
                    "aiUnavailable", true,
                    "aiErrorDetail", "AI audio service unavailable: " + ex.getMessage()
            );
        }
    }

    private void publishAiServiceWarning(ProctoringSession session, String detail) {
        long now = System.currentTimeMillis();
        String sessionId = session.getSessionId();
        Long lastAt = aiUnavailableWarningAt.get(sessionId);
        if (lastAt != null && (now - lastAt) < AI_WARNING_COOLDOWN_MS) {
            return;
        }
        aiUnavailableWarningAt.put(sessionId, now);

        Map<String, Object> payload = new HashMap<>();
        payload.put("event", "WARNING");
        payload.put("warningType", "AI_SERVICE_UNAVAILABLE");
        payload.put("sessionId", sessionId);
        payload.put("message", "AI verification is reconnecting. Your exam continues normally.");
        payload.put("details", detail);
        payload.put("at", LocalDateTime.now().toString());

        messagingTemplate.convertAndSend(
                "/topic/proctoring/session/" + sessionId + "/status",
                payload
        );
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

    private Map<String, Object> registerFaceInAi(String sessionId, String frameBase64) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", sessionId);
        payload.put("imageData", frameBase64);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                aiServiceUrl + "/api/ai/register_face",
                HttpMethod.POST,
                entity,
            new ParameterizedTypeReference<Map<String, Object>>() {}
        );

        return response.getBody() == null ? Map.of() : response.getBody();
    }

    private ProctoringSession findOwnedSessionForStudent(String sessionId, String studentEmail) {
        User student = findStudentByEmail(studentEmail);
        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        if (session.getStudent() == null || !Objects.equals(session.getStudent().getUserId(), student.getUserId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed to access this session");
        }
        return session;
    }

    private User findStudentByEmail(String studentEmail) {
        if (studentEmail == null || studentEmail.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Student identity is required");
        }

        User student = userRepository.findByEmail(studentEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student user not found"));

        if (student.getRole() != User.Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only students can perform this action");
        }
        return student;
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

    @Transactional
    public void reportConcurrentLoginAttempt(Integer studentId, String ipAddress, String userAgent) {
        if (studentId == null) return;

        List<ProctoringSession.SessionStatus> activeStatuses = List.of(
                ProctoringSession.SessionStatus.APPROVED,
                ProctoringSession.SessionStatus.IN_PROGRESS,
                ProctoringSession.SessionStatus.RECONNECTED
        );

        List<ProctoringSession> activeSessions = sessionRepository
                .findByStudent_UserIdAndStatusInOrderByStartedAtDesc(studentId, activeStatuses);

        if (activeSessions.isEmpty()) return;

        for (ProctoringSession session : activeSessions) {
            String details = String.format(
                    "Concurrent login attempt detected during proctored exam. ip=%s, userAgent=%s",
                    ipAddress == null ? "unknown" : ipAddress,
                    userAgent == null ? "unknown" : userAgent
            );

            ProctoringViolation violation = ProctoringViolation.builder()
                    .session(session)
                    .violationType("CONCURRENT_LOGIN_ATTEMPT")
                    .severity("HIGH")
                    .confidence(1.0)
                    .details(details)
                    .build();

            violation = violationRepository.save(violation);

            session.setTotalViolations(session.getTotalViolations() + 1);
            applyRiskAndCounters(session, violation.getViolationType(), violation.getSeverity());
            sessionRepository.save(session);

            ProctoringViolationDto dto = toDto(violation);

            Map<String, Object> alertPayload = new HashMap<>();
            alertPayload.put("event", "ALERT");
            alertPayload.put("sessionId", session.getSessionId());
            alertPayload.put("assessmentId", session.getAssessment().getAssessmentId());
            alertPayload.put("studentId", session.getStudent().getUserId());
            alertPayload.put("studentName", session.getStudent().getFullName());
            alertPayload.put("violations", List.of(dto));
            alertPayload.put("totalViolations", session.getTotalViolations());
            alertPayload.put("totalWarnings", session.getTotalWarnings());
            alertPayload.put("riskScore", session.getRiskScore());
            alertPayload.put("at", LocalDateTime.now().toString());

            messagingTemplate.convertAndSend(
                    "/topic/proctoring/assessment/" + session.getAssessment().getAssessmentId() + "/alerts",
                    alertPayload
            );
            publishSessionState(session, "CONCURRENT_LOGIN_ATTEMPT");
        }
    }

    private void applyRiskAndCounters(ProctoringSession session, String violationType, String severity) {
        String type = violationType == null ? "UNKNOWN" : violationType.trim().toUpperCase(Locale.ROOT);
        String level = severity == null ? "MEDIUM" : severity.trim().toUpperCase(Locale.ROOT);

        if ("AI_SERVICE_UNAVAILABLE".equals(type)) {
            return;
        }

        boolean warning = isWarningEvent(type, level);

        if (warning) {
            session.setTotalWarnings((session.getTotalWarnings() == null ? 0 : session.getTotalWarnings()) + 1);
        } else {
            session.setTotalViolations((session.getTotalViolations() == null ? 0 : session.getTotalViolations()) + 1);
        }

        double currentRisk = session.getRiskScore() == null ? 0.0 : session.getRiskScore();
        double delta = calculateRiskDelta(type, level, warning);
        session.setRiskScore(Math.min(100.0, currentRisk + delta));
    }

    private boolean isWarningEvent(String violationType, String severity) {
        if (violationType != null && violationType.startsWith("WARNING_")) {
            return true;
        }
        return "LOW".equalsIgnoreCase(severity);
    }

    private double calculateRiskDelta(String violationType, String severity, boolean warning) {
        if (warning) {
            return 2.0;
        }

        if ("CRITICAL".equals(severity)) {
            return 30.0;
        }
        if ("HIGH".equals(severity)) {
            return 18.0;
        }

        if (violationType.contains("MULTIPLE") || violationType.contains("PHONE")) {
            return 14.0;
        }
        if (violationType.contains("BOOK") || violationType.contains("DEVICE") || violationType.contains("OBJECT")) {
            return 12.0;
        }
        if (violationType.contains("SUSPICIOUS_BEHAVIOR")) {
            return 16.0;
        }
        if (violationType.contains("SPEAKER") || violationType.contains("VOICE") || violationType.contains("NOISE")) {
            return 10.0;
        }
        if (violationType.contains("TAB") || violationType.contains("FULLSCREEN") || violationType.contains("WINDOW_BLUR")) {
            return 10.0;
        }
        if (violationType.contains("DEVTOOLS") || violationType.contains("RECORDING")) {
            return 12.0;
        }
        return 8.0;
    }
}
>>>>>>> Stashed changes
