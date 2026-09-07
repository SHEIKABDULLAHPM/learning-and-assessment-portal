package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.dto.*;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.model.ProctoringViolation;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.model.ViolationSeverity;
import com.miniprojects.learnandassessportal.model.ViolationTypes;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringActionApprovalRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import com.miniprojects.learnandassessportal.model.ProctoringActionApproval;
import com.miniprojects.learnandassessportal.service.ai.AiProctoringGateway;
import com.miniprojects.learnandassessportal.util.UserAgentParser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.PessimisticLockingFailureException;
import java.sql.SQLException;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.time.ZoneOffset;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProctoringService {

    private final ProctoringSessionRepository sessionRepository;
    private final ProctoringViolationRepository violationRepository;
    private final StudentBookingRepository studentBookingRepository;
    private final AssessmentRepository assessmentRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final SimpMessagingTemplate messagingTemplate;
    private final FrameCacheService frameCacheService;
    private final AiProctoringGateway aiProctoringGateway;
    private final AssessmentResultRepository assessmentResultRepository;
    private final AssessmentSubmissionRepository assessmentSubmissionRepository;
    private final AssessmentService assessmentService;
    private final AuditLogService auditLogService;
    private final AuthorizationPolicyService authorizationPolicyService;
    private final ProctoringActionApprovalRepository actionApprovalRepository;
    private final AiCapacityService aiCapacityService;
    private final AssessmentAttemptRepository attemptRepository;
    private final ExecutionSchedulerService executionSchedulerService;

    @Value("${proctoring.heartbeat-timeout-seconds:45}")
    private long heartbeatTimeoutSeconds;

    @Value("${app.file.storage-dir:/app/uploads/}")
    private String fileStorageDir;

    @Value("${proctoring.identity-confidence-threshold:0.45}")
    private double identityConfidenceThreshold;

    // Low floor for raw face DETECTION confidence (mediapipe). Kept separate from
    // the identity-match threshold so distant/small faces are still accepted as
    // "present" even when their detection confidence is modest, while identity
    // verification still requires a strong match (identityConfidenceThreshold).
    @Value("${proctoring.face-detection-min-confidence:0.05}")
    private double faceDetectionMinConfidence;

    @Value("${proctoring.session-token-ttl-minutes:20}")
    private long sessionTokenTtlMinutes;

    @Value("${proctoring.evidence-retention-days:90}")
    private long evidenceRetentionDays;

    @Value("${proctoring.approval.two-person.enabled:false}")
    private boolean twoPersonApprovalEnabled;

    @Value("${ai.service.require-signed-responses:false}")
    private boolean requireSignedAiResponses;

    @Value("${ai.service.signing-key:}")
    private String aiResponseSigningKey;

    @Value("${ai.service.model-version:}")
    private String aiModelVersion;

    @Value("${ai.service.health-check-timeout-seconds:5}")
    private long healthCheckTimeoutSeconds;

    @Value("${ai.service.circuit-breaker.reset-seconds:30}")
    private long circuitBreakerResetSeconds;

    @Value("${ai.service.circuit-breaker.failure-threshold:5}")
    private int circuitBreakerFailureThreshold;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int AI_ANALYZE_MAX_RETRIES = 3;
    private static final long AI_RETRY_BACKOFF_MS = 250;
    private static final long AI_WARNING_COOLDOWN_MS = 30_000;
    private static final long IDENTITY_MISMATCH_COOLDOWN_MS = 10_000;
    private static final Set<ProctoringSession.SessionStatus> ACTIVE_ENFORCEABLE_STATUSES = EnumSet.of(
            ProctoringSession.SessionStatus.PENDING_APPROVAL,
            ProctoringSession.SessionStatus.APPROVED,
            ProctoringSession.SessionStatus.IN_PROGRESS,
            ProctoringSession.SessionStatus.RECONNECTED);
    private static final Set<ProctoringSession.SessionStatus> STRICT_MONITORING_STATUSES = EnumSet.of(
            ProctoringSession.SessionStatus.IN_PROGRESS,
            ProctoringSession.SessionStatus.RECONNECTED);
    private static final Set<String> BASE_SECURITY_TERMINATION_REASONS = Set.of(
            "TAB_SWITCH_DETECTED",
            "WINDOW_BLUR_DETECTED",
            "FULLSCREEN_EXIT_DETECTED",
            "MULTI_TAB_DETECTED",
            "UNLOAD_ATTEMPT_DETECTED",
            "BROWSER_CLOSED",
            "MANUAL_EXIT",
            "INACTIVITY_TIMEOUT",
            "SESSION_LEFT");
    private static final Set<String> SECURITY_TERMINATION_REASONS = mergeTerminationReasons(
            BASE_SECURITY_TERMINATION_REASONS,
            "SCREEN_SHARE_ENDED",
            "SCREEN_TRACK_ENDED");
    private static final Set<String> REJOIN_BLOCK_TERMINATION_REASONS = mergeTerminationReasons(
            BASE_SECURITY_TERMINATION_REASONS,
            "SCREEN_SHARE_ENDED",
            "SCREEN_TRACK_ENDED",
            "AI_VIOLATION_DETECTED",
            "AUDIO_VIOLATION_DETECTED",
            "CLIENT_VIOLATION_REPORTED",
            "POLICY_MAX_VIOLATIONS_REACHED",
            "TAB_SWITCH_LIMIT_REACHED");
    private static final String INSTRUCTOR_REJOIN_ALLOWED_REASON = "INSTRUCTOR_REJOIN_ALLOWED";
    private static final String REATTEMPT_ALLOWED_REASON = "REATTEMPT_ALLOWED";
    private static final Set<String> INSTRUCTOR_VISIBLE_TERMINATION_REASONS = REJOIN_BLOCK_TERMINATION_REASONS;
    private static final Set<String> AUTO_TERMINATION_EXCLUDED_VIOLATIONS = Set.of(
            "AI_SERVICE_UNAVAILABLE",
            "WARNING_INSTRUCTOR_MESSAGE");
    private static final Set<String> AUTO_SUBMIT_TERMINATION_REASONS = Set.of(
            "INACTIVITY_TIMEOUT",
            "SESSION_LEFT",
            "BROWSER_CLOSED",
            "SCREEN_SHARE_ENDED",
            "SCREEN_TRACK_ENDED",
            "MANUAL_EXIT",
            "TAB_SWITCH_LIMIT_REACHED",
            "POLICY_MAX_VIOLATIONS_REACHED",
            "RISK_THRESHOLD_REACHED",
            "FULLSCREEN_EXIT_DETECTED",
            "MULTI_TAB_DETECTED",
            "UNLOAD_ATTEMPT_DETECTED",
            "CLIENT_VIOLATION_REPORTED",
            "AI_VIOLATION_DETECTED",
            "AUDIO_VIOLATION_DETECTED");
    private static final int DEFAULT_WARNING_THRESHOLD = 6;
    private static final int DEFAULT_TAB_SWITCH_LIMIT = 2;
    private static final int DEFAULT_MAX_VIOLATION_LIMIT = 15;
    private static final int DEFAULT_HEARTBEAT_TIMEOUT_SECONDS = 45;
    private static final double RISK_TERMINATION_THRESHOLD = 100.0;
    private static final long WEBCAM_STALE_THRESHOLD_SECONDS = 6;
    // Screen frames are pushed every 5s; a feed that stops updating for this
    // long (4+ missed frames) is reported to the monitor as disconnected so the
    // green "Screen" badge never outlives the actual stream.
    private static final long SCREEN_STALE_THRESHOLD_SECONDS = 20;
    private final Map<String, Long> aiUnavailableWarningAt = new ConcurrentHashMap<>();
    private final Map<String, Long> identityMismatchCooldownAt = new ConcurrentHashMap<>();
    private final Map<String, Boolean> warningThresholdNotified = new ConcurrentHashMap<>();
    private final Map<String, AiCircuitBreakerState> aiCircuitBreakers = new ConcurrentHashMap<>();
    private final Map<String, LocalDateTime> lastWebcamDisconnectAt = new ConcurrentHashMap<>();
    private final Map<String, Long> lastFrameWsAt = new ConcurrentHashMap<>();

    private static class AiCircuitBreakerState {
        volatile boolean open;
        volatile int consecutiveFailures;
        volatile long openedAt;
        volatile long lastFailureAt;
    }

    private static Set<String> mergeTerminationReasons(Set<String> baseReasons, String... additionalReasons) {
        Set<String> merged = new LinkedHashSet<>(baseReasons);
        merged.addAll(Arrays.asList(additionalReasons));
        return Set.copyOf(merged);
    }

    /**
     * Checks whether the AI service circuit breaker is open for the given
     * session. If open and the reset interval has elapsed, transitions to
     * half-open (returns false so a probe call can be made).
     */
    private boolean isAiCircuitOpen(String sessionId) {
        AiCircuitBreakerState state = aiCircuitBreakers.get(sessionId);
        if (state == null || !state.open) {
            return false;
        }
        if (System.currentTimeMillis() - state.openedAt > circuitBreakerResetSeconds * 1000L) {
            state.open = false;
            state.consecutiveFailures = 0;
            return false;
        }
        return true;
    }

    /**
     * Records an AI service failure for the session-level circuit breaker.
     * Opens the breaker once the consecutive failure threshold is reached.
     */
    private void recordAiFailure(String sessionId) {
        AiCircuitBreakerState state = aiCircuitBreakers.computeIfAbsent(sessionId, k -> new AiCircuitBreakerState());
        state.consecutiveFailures++;
        state.lastFailureAt = System.currentTimeMillis();
        if (state.consecutiveFailures >= circuitBreakerFailureThreshold) {
            state.open = true;
            state.openedAt = System.currentTimeMillis();
            log.warn("AI circuit breaker opened for session {} after {} consecutive failures",
                    sessionId, state.consecutiveFailures);
        }
    }

    /**
     * Records an AI service success for the session-level circuit breaker,
     * resetting the failure count.
     */
    private void recordAiSuccess(String sessionId) {
        AiCircuitBreakerState state = aiCircuitBreakers.get(sessionId);
        if (state != null) {
            state.consecutiveFailures = 0;
            state.open = false;
        }
    }

    /**
     * Verifies the AI service is reachable before starting an AI-proctored session.
     * Throws if the service is unavailable, preventing the session from starting
     * without AI monitoring.
     *
     * <p>The result is cached for a few seconds so 500 students starting within the
     * same minute share one health probe instead of firing 500 HTTP calls at the
     * engine. A healthy result is cached for 15s; a failure is cached only 5s so
     * recovery is picked up quickly while a down engine is still only probed 12x/min.
     */
    private void enforceAiServiceHealth() {
        long now = System.nanoTime();
        long sinceLastCheckMillis = (now - lastAiHealthCheckNanos) / 1_000_000L;
        boolean cacheHealthy = aiHealthCached && lastAiHealthWasHealthy
                && sinceLastCheckMillis < AI_HEALTH_CACHE_HEALTHY_MS;
        boolean cacheFailure = aiHealthCached && !lastAiHealthWasHealthy
                && sinceLastCheckMillis < AI_HEALTH_CACHE_FAILURE_MS;
        if (cacheHealthy || cacheFailure) {
            if (!lastAiHealthWasHealthy) {
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "AI proctoring service is currently unavailable. Please try again later or contact support.");
            }
            return;
        }
        try {
            aiProctoringGateway.health();
            aiHealthCached = true;
            lastAiHealthWasHealthy = true;
            lastAiHealthCheckNanos = now;
        } catch (Exception ex) {
            aiHealthCached = true;
            lastAiHealthWasHealthy = false;
            lastAiHealthCheckNanos = now;
            log.error("AI service health check failed: {}", ex.getMessage());
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "AI proctoring service is currently unavailable. Please try again later or contact support.");
        }
    }

    private static final long AI_HEALTH_CACHE_HEALTHY_MS = 15_000L;
    private static final long AI_HEALTH_CACHE_FAILURE_MS = 5_000L;
    private volatile long lastAiHealthCheckNanos = 0L;
    private volatile boolean aiHealthCached = false;
    private volatile boolean lastAiHealthWasHealthy = false;

    @Scheduled(fixedDelay = 10000)
    @Transactional
    public void enforceHeartbeatTimeouts() {
        List<ProctoringSession.SessionStatus> activeStatuses = List.of(
                ProctoringSession.SessionStatus.IN_PROGRESS,
                ProctoringSession.SessionStatus.RECONNECTED);

        LocalDateTime now = LocalDateTime.now();
        // Frontend heartbeats every 10s; anything heartbeated within the last 10s
        // cannot be stale under any realistic policy, so skip loading it entirely.
        List<ProctoringSession> activeSessions = sessionRepository.findSweepCandidates(
                activeStatuses, now.minusSeconds(10));

        for (ProctoringSession session : activeSessions) {
            if (session.getLastHeartbeatAt() == null) {
                continue;
            }

            Map<String, Object> policy = resolveSessionPolicy(session);
            int heartbeatLimitSeconds = policyInt(policy, "heartbeatTimeoutSeconds", (int) heartbeatTimeoutSeconds);
            boolean disconnectAutoSubmit = policyFlag(policy, "disconnectAutoSubmit", true);
            if (!disconnectAutoSubmit) {
                continue;
            }

            long gapSeconds = Duration.between(session.getLastHeartbeatAt(), now).getSeconds();
            if (gapSeconds > heartbeatLimitSeconds) {
                terminateSessionWithReason(
                        session,
                        "INACTIVITY_TIMEOUT",
                        "TERMINATED_INACTIVITY_TIMEOUT");
            }
        }
    }

    @Scheduled(fixedDelay = 30000)
    @Transactional
    public void enforceApprovedSessionTimeouts() {
        List<ProctoringSession.SessionStatus> staleStatuses = List.of(
                ProctoringSession.SessionStatus.APPROVED);

        LocalDateTime now = LocalDateTime.now();
        List<ProctoringSession> staleSessions = sessionRepository.findSweepCandidates(
                staleStatuses, now.minusSeconds(10));

        for (ProctoringSession session : staleSessions) {
            if (session.getLastHeartbeatAt() == null) {
                long idleMinutes = Duration.between(session.getStartedAt(), now).toMinutes();
                if (idleMinutes > 5) {
                    terminateSessionWithReason(
                            session,
                            "INACTIVITY_TIMEOUT",
                            "TERMINATED_STALE_APPROVED");
                }
                continue;
            }
            Map<String, Object> policy = resolveSessionPolicy(session);
            int heartbeatLimitSeconds = policyInt(policy, "heartbeatTimeoutSeconds", (int) heartbeatTimeoutSeconds);
            long gapSeconds = Duration.between(session.getLastHeartbeatAt(), now).getSeconds();
            if (gapSeconds > heartbeatLimitSeconds) {
                terminateSessionWithReason(
                        session,
                        "INACTIVITY_TIMEOUT",
                        "TERMINATED_STALE_APPROVED");
            }
        }
    }

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void purgeExpiredEvidence() {
        if (evidenceRetentionDays <= 0) {
            return;
        }
        LocalDateTime cutoff = LocalDateTime.now().minusDays(evidenceRetentionDays);
        long deleted = violationRepository.deleteByDetectedAtBefore(cutoff);
        if (deleted > 0) {
            auditLogService.logEvent(
                    "system",
                    "SYSTEM",
                    "EVIDENCE",
                    null,
                    "EVIDENCE_PURGE",
                    Map.of("cutoff", cutoff.toString()),
                    Map.of("deleted", deleted),
                    null,
                    null,
                    "Retention policy");
        }
    }

    @Transactional
    public StartProctoringSessionResponse startSession(StartProctoringSessionRequest request, String authenticatedEmail,
            String ipAddress) {
        if (request.getAssessmentId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "assessmentId is required");
        }

        Assessment assessment = assessmentRepository.findById(request.getAssessmentId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));

        // Never trust request-provided student identifiers. Bind to authenticated
        // principal only.
        User student = findStudentByEmail(authenticatedEmail);

        if (student.getRole() != User.Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only student sessions are supported");
        }

        if (assessmentService.hasCompletedAttempt(assessment.getAssessmentId(), student.getUserId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Assessment already completed. Reattempt is not allowed.");
        }

        // Find the student's active booking via the new booking system.
        Set<StudentBooking.BookingStatus> activeBookingStatuses = Set.of(
                StudentBooking.BookingStatus.BOOKED,
                StudentBooking.BookingStatus.CONFIRMED,
                StudentBooking.BookingStatus.CHECKED_IN);
        StudentBooking studentBooking = studentBookingRepository
                .findActiveBooking(student.getUserId(), assessment.getAssessmentId())
                .stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "No active booking for this assessment. Please book a slot first."));

        BookingSlot bookingSlot = studentBooking.getSlot();
        if (bookingSlot == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Booking slot not found. Please rebook.");
        }

        // Validate the student can start within the booking window.
        LocalDateTime slotStart = bookingSlot.getStartDateTime();
        LocalDateTime slotEnd = bookingSlot.getEndDateTime();
        int slotMinutes = bookingSlot.getDurationMinutes() != null ? bookingSlot.getDurationMinutes()
                : (assessment.getDurationMinutes() != null ? assessment.getDurationMinutes() : 60);
        LocalDateTime nowDateTime = AssessmentSlotTimeUtil.nowDateTime();

        if (nowDateTime.isBefore(slotStart)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can only start the exam after the booking window opens at " + slotStart + ". Current time: " + nowDateTime);
        }
        if (nowDateTime.isAfter(slotEnd)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Your booking window has ended. Please book a new slot.");
        }

        long remainingSlotMinutes = Duration.between(nowDateTime, slotEnd).toMinutes();
        int cappedDuration = Math.min(
                slotMinutes,
                Math.max(1, (int) remainingSlotMinutes));

        // If the student has an active attempt with an effective deadline
        // (including time extensions), use the remaining time from that deadline
        // instead of the raw slot-based cap.
        AssessmentAttempt existingAttempt = attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                        assessment.getAssessmentId(), student.getUserId())
                .orElse(null);
        if (existingAttempt != null && existingAttempt.getEffectiveDeadlineAt() != null) {
            long remainingFromExtension = Duration.between(
                    AssessmentSlotTimeUtil.nowDateTime(), existingAttempt.getEffectiveDeadlineAt()).toMinutes();
            if (remainingFromExtension > 0) {
                cappedDuration = Math.max(cappedDuration, Math.min(
                        slotMinutes + (existingAttempt.getTotalExtensionMinutes() != null ? existingAttempt.getTotalExtensionMinutes() : 0),
                        Math.max(1, (int) remainingFromExtension)));
            }
        }
        Map<String, Object> assessmentPolicy = resolveAssessmentPolicy(assessment);
        boolean aiEnabled = policyFlag(assessmentPolicy, "aiProctoring", true);
        boolean singleDeviceLogin = policyFlag(assessmentPolicy, "singleDeviceLogin", true);

        if (aiEnabled) {
            enforceAiServiceHealth();
        }

        // Serialize session creation per (assessment, student). Two concurrent
        // start requests (double-tap on "Start Exam") would otherwise both pass
        // the no-rejoin / active-session checks inside their own transactions and
        // each INSERT a fresh session — leaving duplicate PENDING sessions. The
        // second caller waits until the first commits, then sees its session.
        synchronized (sessionStartLock(assessment.getAssessmentId(), student.getUserId())) {
            enforceNoRejoinAfterViolationTermination(assessment.getAssessmentId(), student.getUserId());

            // Single-device lock (attempt-scoped): if a session for this
            // (assessment, student) is already active, the new request must NOT
            // silently kill the first session (the old terminateAnyActiveStudentSession
            // behavior let a second device hijack an in-flight exam). Reject the
            // second start instead; the student continues on the original
            // device/tab via the getMyActiveSession resume path.
            if (singleDeviceLogin) {
                List<ProctoringSession.SessionStatus> activeStatuses = List.of(
                        ProctoringSession.SessionStatus.PENDING_APPROVAL,
                        ProctoringSession.SessionStatus.APPROVED,
                        ProctoringSession.SessionStatus.IN_PROGRESS,
                        ProctoringSession.SessionStatus.RECONNECTED);
                boolean alreadyActive = !sessionRepository
                        .findByAssessment_AssessmentIdAndStudent_UserIdAndStatusInOrderByStartedAtDesc(
                                assessment.getAssessmentId(), student.getUserId(), activeStatuses)
                        .isEmpty();
                if (alreadyActive) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "ACTIVE_ASSESSMENT_SESSION_EXISTS");
                }
            }

            // Bind the startable attempt (created at booking, V035) to this exam
            // start: ELIGIBLE + the captured device hash. The attempt is the
            // immutable lifecycle record; the proctoring session below references it
            // so scoring, results and the single-device lock stay attempt-scoped.
            AssessmentAttempt attempt = assessmentService.bindAttemptAtStart(
                    assessment.getAssessmentId(), student.getUserId(),
                    bookingSlot != null ? bookingSlot.getSlotId() : null,
                    safeTrim(request.getDeviceHash(), 128));

            ProctoringSession.ApprovalStatus approvalStatus = aiEnabled
                    ? ProctoringSession.ApprovalStatus.PENDING
                    : ProctoringSession.ApprovalStatus.APPROVED;
            ProctoringSession.SessionStatus sessionStatus = aiEnabled
                    ? ProctoringSession.SessionStatus.PENDING_APPROVAL
                    : ProctoringSession.SessionStatus.APPROVED;

            ProctoringSession session = ProctoringSession.builder()
                    .sessionId(UUID.randomUUID().toString())
                    .assessment(assessment)
                    .student(student)
                    .attempt(attempt)
                    .referenceEmbedding(request.getReferenceEmbedding())
                    .webcamReady(Boolean.TRUE.equals(request.getWebcamReady()))
                    .screenReady(Boolean.TRUE.equals(request.getScreenReady()))
                    .approvalStatus(approvalStatus)
                    .status(sessionStatus)
                    .deviceHash(safeTrim(request.getDeviceHash(), 128))
                    .userAgent(safeTrim(request.getUserAgent(), 255))
                    .devicePlatform(safeTrim(request.getPlatform(), 120))
                    .screenResolution(safeTrim(request.getScreenResolution(), 80))
                    .timezone(safeTrim(request.getTimezone(), 80))
                    .ipAddress(safeTrim(ipAddress, 80))
                    .policySnapshotJson(buildPolicySnapshotJson(assessment))
                    .policyVersion(resolvePolicyVersion(assessment))
                    .build();

            if (!aiEnabled) {
                session.setApprovedAt(LocalDateTime.now());
                session.setLastHeartbeatAt(LocalDateTime.now());
            }

            session = sessionRepository.save(session);

            // Lifecycle: the student has arrived & started the proctoring setup —
            // advance the booking to CHECKED_IN (still ACTIVE, still consumes
            // capacity). IN_PROGRESS is set when the approved session actually runs.
            if (studentBooking.getStatus() == StudentBooking.BookingStatus.BOOKED
                    || studentBooking.getStatus() == StudentBooking.BookingStatus.CONFIRMED) {
                studentBooking.setStatus(StudentBooking.BookingStatus.CHECKED_IN);
                studentBooking.setUpdatedAt(AssessmentSlotTimeUtil.nowDateTime());
                studentBookingRepository.save(studentBooking);
            }

            try {
                // Session persistence should not fail if broker delivery is temporarily
                // unavailable.
                publishSessionState(session, aiEnabled ? "REQUESTED" : "AUTO_APPROVED_NON_AI");
            } catch (RuntimeException ex) {
                log.warn("Failed to publish proctoring state for session {}: {}", session.getSessionId(), ex.getMessage());
            }

            return StartProctoringSessionResponse.builder()
                    .sessionId(session.getSessionId())
                    .assessmentId(assessment.getAssessmentId())
                    .studentId(student.getUserId())
                    .status(session.getStatus().name())
                    .startedAt(session.getStartedAt())
                    .remainingMinutes(cappedDuration)
                    .build();
        }
    }

    private static final ConcurrentHashMap<String, Object> SESSION_START_LOCKS = new ConcurrentHashMap<>();

    private Object sessionStartLock(Long assessmentId, Integer userId) {
        return SESSION_START_LOCKS.computeIfAbsent(assessmentId + ":" + userId, k -> new Object());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getMyActiveSession(Long assessmentId, String studentEmail) {
        User student = findStudentByEmail(studentEmail);
        List<ProctoringSession.SessionStatus> activeStatuses = List.of(
                ProctoringSession.SessionStatus.PENDING_APPROVAL,
                ProctoringSession.SessionStatus.APPROVED,
                ProctoringSession.SessionStatus.IN_PROGRESS,
                ProctoringSession.SessionStatus.RECONNECTED);

        Optional<ProctoringSession> session;
        if (assessmentId != null) {
            session = sessionRepository.findByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
                    assessmentId,
                    student.getUserId(),
                    activeStatuses);
        } else {
            session = sessionRepository.findByStudent_UserIdOrderByStartedAtDesc(student.getUserId())
                    .stream()
                    .filter(s -> activeStatuses.contains(s.getStatus()))
                    .findFirst();
        }

        return session.map(s -> toSessionPayload(s, "MY_ACTIVE"))
                .orElseGet(HashMap::new);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getIntegrationHealth() {
        String status = "UP";
        try {
            aiProctoringGateway.health();
        } catch (Exception ex) {
            status = "DEGRADED";
        }
        return Map.of("status", status);
    }

    @Transactional
    public Map<String, Object> registerFace(String sessionId, RegisterFaceRequest request, String studentEmail) {
        if (request == null || request.getFrameBase64() == null || request.getFrameBase64().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "frameBase64 is required");
        }

        ProctoringSession session = findOwnedSessionForStudent(sessionId, studentEmail);
        session.setWebcamReady(true);
        session = sessionRepository.save(session);

        Double faceConfidence = null;
        Double profileSimilarity = null;
        Double aiThreshold = null;
        double effectiveThreshold = validateConfidenceThreshold(identityConfidenceThreshold);
        boolean identityVerified = false;
        String errorCode = null;
        String errorMessage = null;

        if (isAiMonitoringEnabled(session)) {
            // Capacity admission: the student must hold a slot in the AI engine's
            // MAX_SESSIONS budget before the engine session is created. Enforced
            // DB-side (ai_capacity_leases) so it is race-free and survives backend
            // restarts; release happens on every terminal path + a reconcile sweep.
            if (!aiCapacityService.acquireLease(
                    session.getStudent().getUserId().longValue(),
                    session.getSessionId(),
                    session.getAssessment().getAssessmentId())) {
                // A denial is usually a full budget. It can also be a stale lease on
                // an already-terminated prior session (cascade-deleted DB row); clear
                // any such same-student lease and re-attempt once before giving up.
                aiCapacityService.releaseStudentLeases(session.getStudent().getUserId().longValue());
                if (!aiCapacityService.acquireLease(
                        session.getStudent().getUserId().longValue(),
                        session.getSessionId(),
                        session.getAssessment().getAssessmentId())) {
                    log.warn("AI proctoring capacity reached; rejecting face registration for session {} (student {})",
                            session.getSessionId(), session.getStudent().getUserId());
                    throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                            "AI proctoring capacity reached. All proctoring slots are currently in use. "
                                    + "Please try again in a few minutes.");
                }
            }
            try {
                startAiSession(session, request.getFrameBase64());
            } catch (Exception ex) {
                log.warn("AI session start failed for {}: {}", session.getSessionId(), ex.getMessage());
            }
            // Identity verification is a HARD gate: the live capture must be
            // matched against the student's profile photo. Without a profile
            // photo there is no authoritative reference, so identity CANNOT be
            // verified and the exam must not proceed.
            String profilePhotoBase64 = loadProfilePhotoBase64(session.getStudent());
            if (profilePhotoBase64 == null || profilePhotoBase64.isBlank()) {
                identityVerified = false;
                errorCode = "PROFILE_PHOTO_REQUIRED";
                errorMessage = "A profile photo is required for identity verification. "
                        + "Please upload a clear photo of your face in your profile and retry.";
            } else {
                Map<String, Object> aiFaceResult;
                try {
                    aiFaceResult = registerFaceInAi(session.getSessionId(), request.getFrameBase64(), profilePhotoBase64);
                } catch (Exception ex) {
                    log.warn("AI face registration failed for {}: {}", session.getSessionId(), ex.getMessage());
                    aiFaceResult = Map.of("identityVerified", false, "errorCode", "AI_SERVICE_UNAVAILABLE",
                            "message", "Face registration service is currently unavailable.");
                }
                faceConfidence = toDouble(aiFaceResult.get("faceConfidence"));
                profileSimilarity = toDouble(aiFaceResult.get("profileSimilarity"));
                aiThreshold = toDouble(aiFaceResult.get("confidenceThreshold"));
                effectiveThreshold = aiThreshold != null
                        ? validateConfidenceThreshold(aiThreshold)
                        : validateConfidenceThreshold(identityConfidenceThreshold);
                identityVerified = Boolean.TRUE.equals(aiFaceResult.get("identityVerified"));

                // The AI engine already enforces identity via cosine similarity
                // against the profile photo (FACE_REGISTRATION_CONFIDENCE_THRESHOLD).
                // Only require a minimal raw face-DETECTION confidence here (distant
                // faces have modest detection confidence but can still be validly
                // matched), instead of re-gating identity verification on the
                // identity threshold.
                if (faceConfidence != null) {
                    identityVerified = identityVerified && faceConfidence >= validateConfidenceThreshold(faceDetectionMinConfidence);
                }

                Object rawCode = aiFaceResult.get("errorCode");
                errorCode = rawCode != null ? String.valueOf(rawCode) : null;
                Object rawMsg = aiFaceResult.get("message");
                errorMessage = rawMsg != null ? String.valueOf(rawMsg) : null;
            }
        } else {
            identityVerified = true;
        }

        // Persist the reference face frame only when identity was actually
        // verified. Failed verifications (no profile photo, face not detected,
        // profile mismatch, AI unavailable) must NOT mark the session as
        // identity-verified, and their frames are not used for re-seeding.
        if (identityVerified) {
            session.setReferenceEmbedding(request.getFrameBase64());
            session = sessionRepository.save(session);
        }

        try {
            publishSessionState(session, "FACE_REGISTERED");
        } catch (Exception ex) {
            log.warn("Failed to publish FACE_REGISTERED state for session {}: {}",
                    session.getSessionId(), ex.getMessage());
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", session.getSessionId());
        payload.put("status", "FACE_REGISTERED");
        payload.put("webcamReady", session.getWebcamReady());
        payload.put("faceConfidence", faceConfidence);
        payload.put("profileSimilarity", profileSimilarity);
        payload.put("confidenceThreshold", effectiveThreshold);
        payload.put("identityVerified", identityVerified);
        try {
            payload.put("policy", buildMonitoringPolicyPayload(session));
        } catch (Exception ex) {
            log.warn("Failed to build monitoring policy for session {}: {}",
                    session.getSessionId(), ex.getMessage());
            payload.put("policy", Map.of());
        }
        if (!identityVerified) {
            // Show the value that actually caused the rejection: the profile-photo
            // similarity when it was evaluated, otherwise the raw detection confidence.
            double shownScore = profileSimilarity != null ? profileSimilarity
                    : (faceConfidence != null ? faceConfidence : 0.0);
            String scoreLabel = profileSimilarity != null ? "profile match similarity" : "face detection confidence";
            payload.put("errorCode", errorCode != null ? errorCode : "IDENTITY_MISMATCH");
            payload.put("message", errorMessage != null ? errorMessage :
                    String.format(
                            "Identity verification %s %.2f is below threshold %.2f. Please retry face capture.",
                            scoreLabel, shownScore, effectiveThreshold));
        }
        return payload;
    }

    @Retryable(retryFor = {
            SQLException.class,
            CannotAcquireLockException.class,
            PessimisticLockingFailureException.class
    }, maxAttempts = 3, backoff = @Backoff(delay = 500))

    @Transactional
    public Map<String, Object> updateMediaStatus(String sessionId, UpdateMediaStatusRequest request,
            String studentEmail,
            String sessionToken) {
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "payload is required");
        }

        ProctoringSession session;
        String effectiveToken = (sessionToken != null && !sessionToken.isBlank())
                ? sessionToken
                : (request.getSessionToken() != null && !request.getSessionToken().isBlank()
                        ? request.getSessionToken()
                        : null);
        if (effectiveToken != null) {
            session = findAnalyzableSession(sessionId, effectiveToken, studentEmail);
        } else {
            session = findOwnedSessionForStudent(sessionId, studentEmail);
            if (session.getSessionTokenHash() != null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Session token required for media status updates");
            }
        }
        if (request.getWebcamReady() == null
                && request.getScreenReady() == null
                && (request.getScreenFrameBase64() == null || request.getScreenFrameBase64().isBlank())
                && (request.getReason() == null || request.getReason().isBlank())) {
            log.warn("Ignoring empty media-status update for session {} (student={})", sessionId, studentEmail);
            Map<String, Object> payload = new HashMap<>();
            payload.put("sessionId", session.getSessionId());
            payload.put("status", session.getStatus() == null ? "UNKNOWN" : session.getStatus().name());
            payload.put("webcamReady", session.getWebcamReady());
            payload.put("screenReady", session.getScreenReady());
            payload.put("ignored", true);
            payload.put("reason", "EMPTY_MEDIA_STATUS_PAYLOAD");
            return payload;
        }

        log.info(
                "Updating media status for session {} (student={}): webcamReady={}, screenReady={}, hasScreenFrame={}, reason={}",
                sessionId,
                studentEmail,
                request.getWebcamReady(),
                request.getScreenReady(),
                request.getScreenFrameBase64() != null && !request.getScreenFrameBase64().isBlank(),
                request.getReason());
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
        if (request.getReason() != null && !request.getReason().isBlank() && normalizedReason == null) {
            log.warn(
                    "Ignoring unrecognized media-status reason '{}' for session {}",
                    request.getReason(),
                    sessionId);
        }
        if (shouldTerminateForSecurityReason(normalizedReason) && STRICT_MONITORING_STATUSES.contains(session.getStatus())) {
            session = terminateSessionWithReason(
                    session,
                    normalizedReason,
                    "TERMINATED_SECURITY_POLICY");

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
        try {
            publishSessionState(session, "MEDIA_UPDATED");
        } catch (RuntimeException ex) {
            log.warn(
                    "Failed to publish media status update for session {}: {}",
                    session.getSessionId(),
                    ex.getMessage());
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", session.getSessionId());
        payload.put("status", session.getStatus().name());
        payload.put("webcamReady", session.getWebcamReady());
        payload.put("screenReady", session.getScreenReady());
        payload.put("reason", request.getReason());
        return payload;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getSessionStatus(String sessionId, String studentEmail) {
        ProctoringSession session = validateSessionOwnership(sessionId, studentEmail);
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
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Session not approved by instructor");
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
        session.setSessionTokenIssuedAt(LocalDateTime.now());
        session.setSessionTokenExpiresAt(LocalDateTime.now().plusMinutes(sessionTokenTtlMinutes));
        session.setLastHeartbeatAt(LocalDateTime.now());
        // Mirror the minted token onto the attempt so the single-device lock stays
        // attempt-scoped and the attempt is irreversibly STARTED once the exam runs.
        if (session.getAttempt() != null && session.getAttempt().getAttemptId() != null) {
            assessmentService.bindAttemptSessionToken(session.getAttempt().getAttemptId(), hashToken(sessionToken));
        }
        session = sessionRepository.save(session);
        publishSessionState(session, "STARTED");

        Assessment assessment = session.getAssessment();
        int cappedDuration = assessment.getDurationMinutes() != null ? assessment.getDurationMinutes() : 60;
        try {
            StudentBooking activeBooking = studentBookingRepository
                    .findActiveBooking(session.getStudent().getUserId(), assessment.getAssessmentId())
                    .stream().findFirst().orElse(null);
            if (activeBooking != null && activeBooking.getSlot() != null) {
                BookingSlot bs = activeBooking.getSlot();
                long remainingSlotMinutes = Duration.between(AssessmentSlotTimeUtil.nowDateTime(), bs.getEndDateTime()).toMinutes();
                cappedDuration = Math.min(cappedDuration, Math.max(1, (int) remainingSlotMinutes));
                if (activeBooking.getStatus() != StudentBooking.BookingStatus.IN_PROGRESS) {
                    activeBooking.setStatus(StudentBooking.BookingStatus.IN_PROGRESS);
                    activeBooking.setUpdatedAt(AssessmentSlotTimeUtil.nowDateTime());
                    studentBookingRepository.save(activeBooking);
                }
            }
        } catch (Exception e) {
            log.warn("Could not calculate remaining slot minutes for session {}: {}", sessionId, e.getMessage());
        }

        // If the attempt has a time extension, use remaining time from the
        // effective deadline so the student sees the extended timer immediately.
        AssessmentAttempt approveAttempt = session.getAttempt();
        if (approveAttempt == null && session.getStudent() != null) {
            try {
                approveAttempt = attemptRepository
                        .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                                assessment.getAssessmentId(), session.getStudent().getUserId())
                        .orElse(null);
            } catch (Exception e) {
                log.warn("Could not resolve attempt for approval: {}", e.getMessage());
            }
        }
        if (approveAttempt != null && approveAttempt.getEffectiveDeadlineAt() != null) {
            long remainingFromExtension = Duration.between(
                    AssessmentSlotTimeUtil.nowDateTime(), approveAttempt.getEffectiveDeadlineAt()).toMinutes();
            cappedDuration = Math.max(cappedDuration, Math.max(1, (int) remainingFromExtension));
        }

        return StartApprovedSessionResponse.builder()
                .sessionId(session.getSessionId())
                .status(session.getStatus().name())
                .startedAt(session.getStartedAt())
                .sessionToken(sessionToken)
                .remainingMinutes(cappedDuration)
                .build();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getPendingSessions(Long assessmentId, String instructorEmail) {
        List<ProctoringSession> sessions;
        if (instructorEmail != null) {
            // Instructor-scoped: only sessions for assessments they own.
            sessions = (assessmentId == null
                    ? sessionRepository.findByAssessment_Instructor_EmailAndApprovalStatusOrderByStartedAtDesc(
                            instructorEmail, ProctoringSession.ApprovalStatus.PENDING)
                    : sessionRepository.findByAssessment_AssessmentIdAndApprovalStatusOrderByStartedAtDesc(
                            assessmentId, ProctoringSession.ApprovalStatus.PENDING));
            if (assessmentId != null) {
                assertFacultyAccessToAssessment(assessmentId, instructorEmail);
            }
        } else {
            // Admin (no instructor scope): all pending sessions.
            sessions = (assessmentId == null
                    ? sessionRepository.findByApprovalStatusOrderByStartedAtDesc(
                            ProctoringSession.ApprovalStatus.PENDING)
                    : sessionRepository.findByAssessment_AssessmentIdAndApprovalStatusOrderByStartedAtDesc(
                            assessmentId, ProctoringSession.ApprovalStatus.PENDING));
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
        assertFacultyAccessToAssessment(session.getAssessment().getAssessmentId(), facultyEmail);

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
        assertFacultyAccessToAssessment(session.getAssessment().getAssessmentId(), facultyEmail);

        session.setApprovalStatus(ProctoringSession.ApprovalStatus.REJECTED);
        session.setStatus(ProctoringSession.SessionStatus.REJECTED);
        session.setRejectedBy(faculty);
        session.setRejectedAt(LocalDateTime.now());
        session.setRejectionReason(reason == null ? "Rejected by instructor" : reason);
        session.setSessionTokenHash(null);
        session.setSessionTokenExpiresAt(null);
        session.setSessionTokenIssuedAt(null);
        session = sessionRepository.save(session);
        frameCacheService.removeSession(session.getSessionId());
        releaseAiSession(session);

        publishSessionState(session, "REJECTED");
        return toSessionPayload(session, "REJECTED");
    }

    // NOT read-only: live monitoring enforces webcam staleness, which records
    // CAMERA_DISCONNECTED violations (INSERT) and updates session rows. Running
    // those writes inside a read-only transaction fails with
    // "Connection is read-only" and breaks the instructor monitor entirely.
    @Transactional
    public List<Map<String, Object>> getMonitorSessions(Long assessmentId, String instructorEmail) {
        List<ProctoringSession.SessionStatus> monitorStatuses = List.of(
                ProctoringSession.SessionStatus.APPROVED,
                ProctoringSession.SessionStatus.IN_PROGRESS,
                ProctoringSession.SessionStatus.RECONNECTED,
                ProctoringSession.SessionStatus.TERMINATED);

        List<ProctoringSession> sessions;
        if (instructorEmail != null) {
            // Instructor-scoped: only sessions for assessments they own.
            sessions = (assessmentId == null
                    ? sessionRepository.findByAssessment_Instructor_EmailAndStatusInOrderByStartedAtDesc(
                            instructorEmail, monitorStatuses)
                    : sessionRepository.findByAssessment_AssessmentIdAndStatusInOrderByStartedAtDesc(
                            assessmentId, monitorStatuses));
            if (assessmentId != null) {
                assertFacultyAccessToAssessment(assessmentId, instructorEmail);
            }
        } else {
            // Admin (no instructor scope): all monitorable sessions.
            sessions = (assessmentId == null
                    ? sessionRepository.findByStatusInOrderByStartedAtDesc(monitorStatuses)
                    : sessionRepository.findByAssessment_AssessmentIdAndStatusInOrderByStartedAtDesc(assessmentId,
                            monitorStatuses));
        }

        sessions = sessions.stream()
                .filter(s -> s.getStatus() != ProctoringSession.SessionStatus.TERMINATED
                        || isRejoinBlockedTermination(s))
                .filter(s -> {
                    // Exclude sessions where the assessment slot is already COMPLETED
                    // (auto-submitted or manually submitted — assessment is done)
                    return studentBookingRepository.findActiveBooking(s.getStudent().getUserId(), s.getAssessment().getAssessmentId())
                            .stream().findFirst()
                            .map(sb -> sb.getStatus() != StudentBooking.BookingStatus.COMPLETED)
                            .orElse(true);
                })
                .toList();

        // Deduplicate: keep only the latest session per student to avoid
        // showing multiple panels for the same student in the faculty monitor.
        Map<Integer, ProctoringSession> latestPerStudent = new LinkedHashMap<>();
        for (ProctoringSession s : sessions) {
            Integer sid = s.getStudent().getUserId();
            latestPerStudent.merge(sid, s, (a, b) ->
                    a.getStartedAt().isAfter(b.getStartedAt()) ? a : b);
        }
        List<ProctoringSession> deduplicated = List.copyOf(latestPerStudent.values());

        // Fetch latest violation per session in one query
        List<String> sessionIds = deduplicated.stream().map(ProctoringSession::getSessionId).toList();
        Map<String, ProctoringViolation> latestViolations = new HashMap<>();
        if (!sessionIds.isEmpty()) {
            List<ProctoringViolation> violations = violationRepository
                    .findBySession_SessionIdInOrderByDetectedAtDesc(sessionIds);
            for (ProctoringViolation v : violations) {
                latestViolations.putIfAbsent(v.getSession().getSessionId(), v);
            }
        }

        return deduplicated.stream()
                .map(s -> {
                    ProctoringSession refreshed = enforceWebcamStaleness(s);
                    Map<String, Object> payload = toSessionPayload(refreshed, "LIVE");
                    // Live readiness reflects actual frame flow, not the
                    // creation-time session flags. A webcam/screen stream that
                    // has stopped producing frames (loop never started, student
                    // closed the tab, track ended silently) flips the monitor's
                    // Cam/Screen badge to disconnected and hides the feed — and
                    // recovers automatically the moment frames resume.
                    long now = System.currentTimeMillis();
                    Long webcamAgeMs = frameCacheService.getWebcamFrameAgeMs(s.getSessionId());
                    payload.put("webcamReady", webcamAgeMs != null
                            && now - webcamAgeMs <= WEBCAM_STALE_THRESHOLD_SECONDS * 1000L);
                    Long screenAgeMs = frameCacheService.getScreenFrameAgeMs(s.getSessionId());
                    payload.put("screenReady", screenAgeMs != null
                            && now - screenAgeMs <= SCREEN_STALE_THRESHOLD_SECONDS * 1000L);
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
    public AnalyzeFrameResponse analyzeFrame(String sessionId, String sessionToken, AnalyzeFrameRequest request,
            String studentEmail) {
        ProctoringSession session = findAnalyzableSession(sessionId, sessionToken, studentEmail);

        if (request.getFrameBase64() == null || request.getFrameBase64().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "frameBase64 is required");
        }

        // Cache latest webcam frame for faculty live feed
        frameCacheService.cacheWebcamFrame(sessionId, request.getFrameBase64());

        if (!isAiMonitoringEnabled(session)) {
            return AnalyzeFrameResponse.builder()
                    .sessionId(session.getSessionId())
                    .processingMs(0L)
                    .totalViolations(session.getTotalViolations())
                    .violations(List.of())
                    .build();
        }

        if (isAiCircuitOpen(session.getSessionId())) {
            recordAiFailure(session.getSessionId());
            return AnalyzeFrameResponse.builder()
                    .sessionId(session.getSessionId())
                    .processingMs(0L)
                    .totalViolations(session.getTotalViolations())
                    .violations(List.of())
                    .build();
        }

        Map<String, Object> aiResponse = callAiService(session, request);
        validateAiResponseIntegrity(session.getSessionId(), aiResponse);
        if (Boolean.TRUE.equals(aiResponse.get("aiUnavailable"))) {
            String detail = String.valueOf(aiResponse.getOrDefault("aiErrorDetail", "AI service unavailable"));
            publishAiServiceWarning(session, detail);
        }

        List<Map<String, Object>> violationsRaw = objectMapper.convertValue(
                aiResponse.getOrDefault("violations", List.of()),
                new TypeReference<>() {
                });

        List<ProctoringViolationDto> violationDtos = new ArrayList<>();

        for (Map<String, Object> item : violationsRaw) {
            String violationType = extractViolationType(item);
            if ("AI_SERVICE_UNAVAILABLE".equalsIgnoreCase(violationType)) {
                continue;
            }
            if (!shouldTrackViolation(session, violationType)) {
                continue;
            }
            String severity = ViolationSeverity.from(
                    String.valueOf(item.getOrDefault("severity", "MEDIUM"))).name();
            Double confidence = toDouble(item.get("confidence"));
            if (confidence != null) {
                confidence = Math.max(0.0, Math.min(1.0, confidence));
            }
            Object detailsObj = item.get("details");
            String details = detailsObj == null ? "" : String.valueOf(detailsObj);
            String frameId = request.getFrameId();

            String screenshotData = captureViolationScreenshot(session);

            ProctoringViolation violation = ProctoringViolation.builder()
                    .session(session)
                    .violationType(violationType)
                    .severity(severity)
                    .confidence(confidence)
                    .details(details)
                    .frameId(frameId)
                    .screenshotData(screenshotData)
                    .build();

            violation = violationRepository.save(violation);

            violationDtos.add(ProctoringViolationDto.builder()
                    .violationType(violation.getViolationType())
                    .severity(violation.getSeverity())
                    .confidence(violation.getConfidence())
                    .details(violation.getDetails())
                    .frameId(violation.getFrameId())
                    .screenshotData(screenshotData)
                    .timestamp(violation.getDetectedAt() == null ? LocalDateTime.now() : violation.getDetectedAt())
                    .build());

            applyRiskAndCounters(session, violationType, severity);
        }

        // Continuous identity verification: check if the AI response indicates
        // the current frame does not match the registered face.
        if (!violationDtos.stream().anyMatch(v -> ViolationTypes.IDENTITY_MISMATCH.equals(v.getViolationType()))) {
            Map<String, Object> policy = resolveSessionPolicy(session);
            boolean continuousIdentityVerification = policyFlag(policy, "continuousIdentityVerification", false);
            if (continuousIdentityVerification) {
                Object identityMatchObj = aiResponse.get("identityMatch");
                Object identityVerifiedObj = aiResponse.get("identityVerified");
                boolean identityMismatch = Boolean.FALSE.equals(identityMatchObj)
                        || Boolean.FALSE.equals(identityVerifiedObj);
                if (identityMismatch) {
                    long now = System.currentTimeMillis();
                    Long lastMismatchAt = identityMismatchCooldownAt.get(session.getSessionId());
                    if (lastMismatchAt == null || (now - lastMismatchAt) >= IDENTITY_MISMATCH_COOLDOWN_MS) {
                        identityMismatchCooldownAt.put(session.getSessionId(), now);
                        String mismatchDetails = "Continuous identity verification detected face mismatch";
                        Double mismatchConfidence = toDouble(aiResponse.get("identityConfidence"));
                        if (mismatchConfidence != null) {
                            mismatchConfidence = Math.max(0.0, Math.min(1.0, mismatchConfidence));
                            mismatchDetails += String.format(" (confidence: %.2f)", mismatchConfidence);
                        }
                        ProctoringViolation mismatchViolation = ProctoringViolation.builder()
                                .session(session)
                                .violationType(ViolationTypes.IDENTITY_MISMATCH)
                                .severity(ViolationSeverity.MEDIUM.name())
                                .confidence(mismatchConfidence)
                                .details(mismatchDetails)
                                .frameId(request.getFrameId())
                                .screenshotData(captureViolationScreenshot(session))
                                .build();
                        mismatchViolation = violationRepository.save(mismatchViolation);
                        ProctoringViolationDto mismatchDto = ProctoringViolationDto.builder()
                                .violationType(mismatchViolation.getViolationType())
                                .severity(mismatchViolation.getSeverity())
                                .confidence(mismatchViolation.getConfidence())
                                .details(mismatchViolation.getDetails())
                                .frameId(mismatchViolation.getFrameId())
                                .screenshotData(mismatchViolation.getScreenshotData())
                                .timestamp(mismatchViolation.getDetectedAt() == null
                                        ? LocalDateTime.now()
                                        : mismatchViolation.getDetectedAt())
                                .build();
                        violationDtos.add(mismatchDto);
                        applyRiskAndCounters(session, ViolationTypes.IDENTITY_MISMATCH, ViolationSeverity.MEDIUM.name());
                    }
                }
            }
        }

        session.setLastFrameAt(LocalDateTime.now());
        enforceImmediateTerminationOnDetectedViolations(session, violationDtos, "AI_VIOLATION_DETECTED");
        sessionRepository.save(session);

        if (!violationDtos.isEmpty()) {
            publishViolationDetectedEvent(session, violationDtos, "AI_FRAME");
            Map<String, Object> alertPayload = new HashMap<>();
            alertPayload.put("event", "ALERT");
            alertPayload.put("eventType", "VIOLATION_ALERT");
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
                    alertPayload);
        }
                // Throttle the per-frame broadcast: publishing the full session payload on every
        // frame (≈1.3 msg/s/session × 3 topics) floods the broker and the instructor
        // monitor. Emit at most every 2s, or immediately when there is a violation alert.
        long nowMs = System.currentTimeMillis();
        Long lastFrameWs = lastFrameWsAt.get(session.getSessionId());
        if (lastFrameWs == null || nowMs - lastFrameWs >= 2000 || !violationDtos.isEmpty()) {
            lastFrameWsAt.put(session.getSessionId(), nowMs);
            publishSessionState(session, "FRAME_ANALYZED");
        }

        Long processingMs = toLong(aiResponse.getOrDefault("processing_ms", 0));

        return AnalyzeFrameResponse.builder()
                .sessionId(session.getSessionId())
                .processingMs(processingMs)
                .totalViolations(session.getTotalViolations())
                .violations(violationDtos)
                .identityVerified(boolOrNull(aiResponse.get("identityVerified")))
                .identityMatch(boolOrNull(aiResponse.get("identityMatch")))
                .identityConfidence(toDouble(aiResponse.get("identityConfidence")))
                .build();
    }

    @Transactional
    public AnalyzeFrameResponse analyzeAudio(String sessionId, String sessionToken, AnalyzeAudioRequest request,
            String studentEmail) {
        ProctoringSession session = findAnalyzableSession(sessionId, sessionToken, studentEmail);

        if (request.getAudioBase64() == null || request.getAudioBase64().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "audioBase64 is required");
        }

        if (!isAiMonitoringEnabled(session) || !isAudioMonitoringEnabled(session)) {
            return AnalyzeFrameResponse.builder()
                    .sessionId(session.getSessionId())
                    .processingMs(0L)
                    .totalViolations(session.getTotalViolations())
                    .violations(List.of())
                    .build();
        }

        if (isAiCircuitOpen(session.getSessionId())) {
            recordAiFailure(session.getSessionId());
            return AnalyzeFrameResponse.builder()
                    .sessionId(session.getSessionId())
                    .processingMs(0L)
                    .totalViolations(session.getTotalViolations())
                    .violations(List.of())
                    .build();
        }

        Map<String, Object> aiResponse = callAiAudioService(session, request);
        validateAiResponseIntegrity(session.getSessionId(), aiResponse);
        if (Boolean.TRUE.equals(aiResponse.get("aiUnavailable"))) {
            String detail = String.valueOf(aiResponse.getOrDefault("aiErrorDetail", "AI audio service unavailable"));
            publishAiServiceWarning(session, detail);
        }

        List<Map<String, Object>> violationsRaw = objectMapper.convertValue(
                aiResponse.getOrDefault("violations", List.of()),
                new TypeReference<>() {
                });

        List<ProctoringViolationDto> violationDtos = new ArrayList<>();

        for (Map<String, Object> item : violationsRaw) {
            String violationType = extractViolationType(item);
            if ("AI_SERVICE_UNAVAILABLE".equalsIgnoreCase(violationType)) {
                continue;
            }
            if (!shouldTrackViolation(session, violationType)) {
                continue;
            }

            String severity = ViolationSeverity.from(
                    String.valueOf(item.getOrDefault("severity", "MEDIUM"))).name();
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
                    .screenshotData(captureViolationScreenshot(session))
                    .build();

            violation = violationRepository.save(violation);

            violationDtos.add(ProctoringViolationDto.builder()
                    .violationType(violation.getViolationType())
                    .severity(violation.getSeverity())
                    .confidence(violation.getConfidence())
                    .details(violation.getDetails())
                    .frameId(violation.getFrameId())
                    .screenshotData(violation.getScreenshotData())
                    .timestamp(violation.getDetectedAt() == null ? LocalDateTime.now() : violation.getDetectedAt())
                    .build());

            applyRiskAndCounters(session, violationType, severity);
        }

        sessionRepository.save(session);
        enforceImmediateTerminationOnDetectedViolations(session, violationDtos, "AUDIO_VIOLATION_DETECTED");

        if (!violationDtos.isEmpty()) {
            publishViolationDetectedEvent(session, violationDtos, "AI_AUDIO");
            Map<String, Object> alertPayload = new HashMap<>();
            alertPayload.put("event", "ALERT");
            alertPayload.put("eventType", "VIOLATION_ALERT");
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
                    alertPayload);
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
    public EndProctoringSessionResponse endSessionByStudent(String sessionId, String studentEmail) {
        ProctoringSession session = validateSessionOwnership(sessionId, studentEmail);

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
        session.setSessionTokenIssuedAt(null);
        session.setSessionTokenExpiresAt(null);
        sessionRepository.save(session);
        frameCacheService.removeSession(session.getSessionId());
        releaseAiSession(session);
        publishSessionState(session, "ENDED");

        return EndProctoringSessionResponse.builder()
                .sessionId(session.getSessionId())
                .status(session.getStatus().name())
                .totalViolations(session.getTotalViolations())
                .endedAt(session.getEndedAt())
                .build();
    }

    /**
     * Reconciles any still-open proctoring session for a (assessment, student) pair
     * with an instructor-driven slot-status change on the Student Allocations page.
     *
     * Per policy these are SYSTEM/AUDIT actions and must NOT be recorded as student
     * misconduct (no violation is created; audit events are logged by the caller):
     *
     * - CANCELLED / slot deleted while active: terminates the live session (clears its
     *   token, drops the frame cache, publishes TERMINATED_BY_SLOT_CANCELLATION) so the
     *   monitor stops showing a feed and no further violations are recorded. All
     *   historical violations/evidence are preserved.
     * - COMPLETED: ends the session (COMPLETED when it was live/IN_PROGRESS, else
     *   TERMINATED) and clears the frame cache (ended at publishes ENDED).
     * - IN_PROGRESS / BOOKED / CONFIRMED: the session is NOT auto-started here — it must
     *   only begin when the student actually starts the assessment and passes the required
     *   checks (handled by startProctoringSession). Pre-exam states are a no-op.
     *
     * Terminal/ended sessions are never touched; the call is idempotent and a no-op when
     * no non-terminal session exists.
     */
    @Transactional
    public void syncActiveSessionToSlotStatus(Long assessmentId, Integer studentId,
            StudentBooking.BookingStatus bookingStatus) {
        List<ProctoringSession.SessionStatus> nonTerminal = List.of(
                ProctoringSession.SessionStatus.PENDING_APPROVAL,
                ProctoringSession.SessionStatus.APPROVED,
                ProctoringSession.SessionStatus.IN_PROGRESS,
                ProctoringSession.SessionStatus.RECONNECTED);

        sessionRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdAndStatusInOrderByStartedAtDesc(assessmentId, studentId, nonTerminal)
                .forEach(session -> {
                    switch (bookingStatus) {
                        case CANCELLED -> {
                            session.setStatus(ProctoringSession.SessionStatus.TERMINATED);
                            session.setEndedAt(LocalDateTime.now());
                            session.setSessionTokenHash(null);
                            session.setSessionTokenIssuedAt(null);
                            session.setSessionTokenExpiresAt(null);
                            sessionRepository.save(session);
                            frameCacheService.removeSession(session.getSessionId());
                            releaseAiSession(session);
                            publishSessionState(session, "TERMINATED_BY_SLOT_CANCELLATION");
                        }
                        case COMPLETED -> {
                            boolean wasLive = session.getStatus() == ProctoringSession.SessionStatus.IN_PROGRESS
                                    || session.getStatus() == ProctoringSession.SessionStatus.RECONNECTED;
                            session.setStatus(wasLive
                                    ? ProctoringSession.SessionStatus.COMPLETED
                                    : ProctoringSession.SessionStatus.TERMINATED);
                            session.setEndedAt(LocalDateTime.now());
                            session.setSessionTokenHash(null);
                            session.setSessionTokenIssuedAt(null);
                            session.setSessionTokenExpiresAt(null);
                            sessionRepository.save(session);
                            frameCacheService.removeSession(session.getSessionId());
                            releaseAiSession(session);
                            publishSessionState(session, wasLive ? "ENDED" : "TERMINATED_BY_SLOT_COMPLETION");
                        }
                        default -> {
                            /* IN_PROGRESS / BOOKED / CONFIRMED: never auto-start a session here */
                        }
                    }
                });
    }

    @Transactional
    public EndProctoringSessionResponse terminateSessionByFaculty(String sessionId, String facultyEmail) {
        findFacultyByEmail(facultyEmail);

        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        assertFacultyAccessToAssessment(session.getAssessment().getAssessmentId(), facultyEmail);
        if (!ensureTwoPersonApproval(session, "TERMINATE", facultyEmail, "Instructor termination")) {
            return EndProctoringSessionResponse.builder()
                    .sessionId(session.getSessionId())
                    .status("PENDING_APPROVAL")
                    .totalViolations(session.getTotalViolations())
                    .endedAt(null)
                    .build();
        }

        String beforeStatus = session.getStatus().name();
        session.setStatus(ProctoringSession.SessionStatus.TERMINATED);
        session.setEndedAt(LocalDateTime.now());
        session.setSessionTokenHash(null);
        session.setSessionTokenExpiresAt(null);
        session.setSessionTokenIssuedAt(null);
        sessionRepository.save(session);
        frameCacheService.removeSession(session.getSessionId());
        releaseAiSession(session);
        publishSessionState(session, "TERMINATED_BY_INSTRUCTOR");

        auditLogService.logEvent(
                facultyEmail,
                null,
                "PROCTORING_SESSION",
                session.getSessionId(),
                "TERMINATE_SESSION",
                Map.of("status", beforeStatus),
                Map.of("status", session.getStatus().name()),
                null,
                null,
                "Instructor termination");

        return EndProctoringSessionResponse.builder()
                .sessionId(session.getSessionId())
                .status(session.getStatus().name())
                .totalViolations(session.getTotalViolations())
                .endedAt(session.getEndedAt())
                .build();
    }

    @Transactional
    public Map<String, Object> allowRejoinByInstructor(String sessionId, String instructorEmail) {
        findFacultyByEmail(instructorEmail);

        ProctoringSession referenceSession = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        assertFacultyAccessToAssessment(referenceSession.getAssessment().getAssessmentId(), instructorEmail);
        Long assessmentId = referenceSession.getAssessment().getAssessmentId();
        Integer studentId = referenceSession.getStudent().getUserId();

        List<ProctoringSession> blockedSessions = sessionRepository
                .findByAssessment_AssessmentIdOrderByStartedAtDesc(assessmentId)
                .stream()
                .filter(s -> Objects.equals(s.getStudent().getUserId(), studentId))
                .filter(this::isRejoinBlockedTermination)
                .toList();

        if (blockedSessions.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Student is not blocked for rejoin");
        }

        LocalDateTime now = LocalDateTime.now();
        for (ProctoringSession blockedSession : blockedSessions) {
            blockedSession.setRejectionReason(INSTRUCTOR_REJOIN_ALLOWED_REASON);
            blockedSession.setEndedAt(blockedSession.getEndedAt() == null ? now : blockedSession.getEndedAt());
            sessionRepository.save(blockedSession);

            // Publish a dedicated unblock signal to the student's status topic and the
            // assessment alerts topic. The session ROW stays terminal, so we must NOT push
            // session.getStatus().name() (a terminal TERMINATED/INVALIDATED) as `status`
            // here — the student client would otherwise tear out and force-exit instead of
            // rejoining. Instead we emit a virtual REJOIN_ALLOWED status with
            // rejoinAllowed=true so the client surfaces a resume path.
            Map<String, Object> unblock = new HashMap<>();
            unblock.put("event", "REJOIN_UNBLOCKED_BY_INSTRUCTOR");
            unblock.put("eventType", "SESSION_STATUS_CHANGE");
            unblock.put("legacyEvent", "REJOIN_ALLOWED");
            unblock.put("sessionId", blockedSession.getSessionId());
            unblock.put("assessmentId", assessmentId);
            unblock.put("studentId", studentId);
            unblock.put("studentName", blockedSession.getStudent() != null
                    ? blockedSession.getStudent().getFullName() : null);
            unblock.put("status", "REJOIN_ALLOWED");
            unblock.put("rejoinAllowed", true);
            unblock.put("blocked", false);
            unblock.put("sessionLifecycleState", "ACTIVE");
            unblock.put("overrideState", "ACTIVE");
            unblock.put("timestamp", now.toString());
            messagingTemplate.convertAndSend(
                    "/topic/proctoring/session/" + blockedSession.getSessionId() + "/status",
                    unblock);
            messagingTemplate.convertAndSend(
                    "/topic/proctoring/assessment/" + assessmentId + "/alerts",
                    unblock);
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", referenceSession.getSessionId());
        payload.put("assessmentId", assessmentId);
        payload.put("studentId", studentId);
        payload.put("clearedBlocks", blockedSessions.size());
        payload.put("status", INSTRUCTOR_REJOIN_ALLOWED_REASON);
        payload.put("message", "Rejoin has been allowed for this student");
        payload.put("timestamp", now.toString());
        return payload;
    }

    @Transactional(readOnly = true)

    /** Proctoring summary for a student's latest session on an assessment (result screen). */
    public ProctoringDetailsDto getStudentProctoringDetails(Long assessmentId, Integer userId) {        return sessionRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByStartedAtDesc(assessmentId, userId)
                .map(this::toProctoringDetailsDto)
                .orElse(null);
    }

    private ProctoringDetailsDto toProctoringDetailsDto(ProctoringSession session) {
        List<ProctoringViolationDto> events = violationRepository
                .findBySession_SessionIdOrderByDetectedAtDesc(session.getSessionId())
                .stream()
                .map(this::toDto)
                .toList();

        long fullscreenExits = events.stream()
                .filter(e -> "FULLSCREEN_EXIT_DETECTED".equalsIgnoreCase(e.getViolationType())
                        || "FULLSCREEN_EXIT".equalsIgnoreCase(e.getViolationType()))
                .count();

        java.time.LocalDateTime endAt = session.getEndedAt();
        if (endAt == null) endAt = session.getLastFrameAt();
        long duration = (session.getStartedAt() == null || endAt == null) ? 0L
                : java.time.Duration.between(session.getStartedAt(), endAt).getSeconds();
        if (duration < 0) duration = 0;

        return ProctoringDetailsDto.builder()
                .sessionId(session.getSessionId())
                .status(session.getStatus().name())
                .ipAddress(session.getIpAddress())
                .os(UserAgentParser.parseOs(session.getUserAgent()))
                .browser(UserAgentParser.parseBrowser(session.getUserAgent()))
                .device(UserAgentParser.parseDevice(session.getUserAgent()))
                .devicePlatform(session.getDevicePlatform())
                .screenResolution(session.getScreenResolution())
                .timezone(session.getTimezone())
                .startedAt(session.getStartedAt())
                .endedAt(session.getEndedAt())
                .durationSeconds(duration)
                .tabSwitchCount(session.getTabSwitchCount())
                .fullscreenExitCount((int) fullscreenExits)
                .totalViolations(session.getTotalViolations())
                .totalWarnings(session.getTotalWarnings())
                .events(events)
                .build();
    }

    @Transactional(readOnly = true)
    public ProctoringSessionLogsResponse getSessionLogs(String sessionId, String reviewerEmail) {
        findFacultyByEmail(reviewerEmail);
        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));
        assertFacultyAccessToAssessment(session.getAssessment().getAssessmentId(), reviewerEmail);

        List<ProctoringViolationDto> logs = violationRepository.findBySession_SessionIdOrderByDetectedAtDesc(sessionId)
                .stream()
                .map(this::toDto)
                .toList();

        ProctoringSessionLogsResponse response = ProctoringSessionLogsResponse.builder()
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
        auditLogService.logEvent(
                reviewerEmail,
                null,
                "EVIDENCE",
                session.getSessionId(),
                "EVIDENCE_SESSION_LOG_ACCESS",
                null,
                Map.of("count", logs.size()),
                null,
                null,
                "Session logs viewed");
        return response;
    }

    @Transactional(readOnly = true)
    public List<ProctoringViolationDto> getAssessmentLogs(Long assessmentId, String reviewerEmail) {
        assertFacultyAccessToAssessment(assessmentId, reviewerEmail);
        List<ProctoringViolationDto> logs = violationRepository
                .findBySession_Assessment_AssessmentIdOrderByDetectedAtDesc(assessmentId)
                .stream()
                .map(this::toDto)
                .toList();
        auditLogService.logEvent(
                reviewerEmail,
                null,
                "EVIDENCE",
                String.valueOf(assessmentId),
                "EVIDENCE_ASSESSMENT_LOG_ACCESS",
                null,
                Map.of("count", logs.size()),
                null,
                null,
                "Assessment logs viewed");
        return logs;
    }

    @Transactional(readOnly = true)
    public List<ProctoringViolationDto> getAllAssessmentLogs(String reviewerEmail) {
        List<ProctoringViolationDto> logs = violationRepository
                .findBySession_Assessment_Instructor_EmailOrderByDetectedAtDesc(reviewerEmail)
                .stream()
                .map(this::toDto)
                .toList();
        auditLogService.logEvent(
                reviewerEmail,
                null,
                "EVIDENCE",
                "ALL",
                "EVIDENCE_ALL_ASSESSMENT_LOG_ACCESS",
                null,
                Map.of("count", logs.size()),
                null,
                null,
                "All assessment logs viewed");
        return logs;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAssessmentSummary(Long assessmentId, String reviewerEmail) {
        assertFacultyAccessToAssessment(assessmentId, reviewerEmail);
        List<ProctoringSession> sessions = sessionRepository
                .findByAssessment_AssessmentIdOrderByStartedAtDesc(assessmentId);
        List<ProctoringViolation> logs = violationRepository
                .findBySession_Assessment_AssessmentIdOrderByDetectedAtDesc(assessmentId);

        int totalViolations = 0;
        int totalWarnings = 0;
        double riskSum = 0.0;
        double maxRisk = 0.0;
        Map<String, Integer> statusCounts = new HashMap<>();

        // Deduplicate: keep only the latest session per student
        Map<Integer, ProctoringSession> latestPerStudent = new LinkedHashMap<>();
        for (ProctoringSession session : sessions) {
            Integer sid = session.getStudent() == null ? -1 : session.getStudent().getUserId();
            latestPerStudent.merge(sid, session, (a, b) ->
                    a.getStartedAt() != null && b.getStartedAt() != null
                            ? (a.getStartedAt().isAfter(b.getStartedAt()) ? a : b)
                            : (a.getStartedAt() != null ? a : b));
        }

        List<Map<String, Object>> candidates = new ArrayList<>();
        for (ProctoringSession session : latestPerStudent.values()) {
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
            row.put("rejectionReason", session.getRejectionReason());
            row.put("blocked", isRejoinBlockedTermination(session));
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
        auditLogService.logEvent(
            reviewerEmail,
            null,
            "EVIDENCE",
            String.valueOf(assessmentId),
            "EVIDENCE_SUMMARY_ACCESS",
            null,
            Map.of("sessionCount", sessions.size(), "violationCount", logs.size()),
            null,
            null,
            "Assessment summary viewed");
        return payload;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAllAssessmentSummary(String reviewerEmail) {
        List<ProctoringSession> sessions = sessionRepository
                .findByAssessment_Instructor_EmailOrderByStartedAtDesc(reviewerEmail);
        List<ProctoringViolation> logs = violationRepository
                .findBySession_Assessment_Instructor_EmailOrderByDetectedAtDesc(reviewerEmail);

        int totalViolations = 0;
        int totalWarnings = 0;
        double riskSum = 0.0;
        double maxRisk = 0.0;
        Map<String, Integer> statusCounts = new HashMap<>();

        Map<Integer, ProctoringSession> latestPerStudent = new LinkedHashMap<>();
        for (ProctoringSession session : sessions) {
            Integer sid = session.getStudent() == null ? -1 : session.getStudent().getUserId();
            latestPerStudent.merge(sid, session, (a, b) ->
                    a.getStartedAt() != null && b.getStartedAt() != null
                            ? (a.getStartedAt().isAfter(b.getStartedAt()) ? a : b)
                            : (a.getStartedAt() != null ? a : b));
        }

        List<Map<String, Object>> candidates = new ArrayList<>();
        for (ProctoringSession session : latestPerStudent.values()) {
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
            row.put("rejectionReason", session.getRejectionReason());
            row.put("blocked", isRejoinBlockedTermination(session));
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
        payload.put("assessmentId", null);
        payload.put("timestamp", LocalDateTime.now().toString());
        payload.put("candidateCount", sessions.size());
        payload.put("totalEvents", logs.size());
        payload.put("totalViolations", totalViolations);
        payload.put("totalWarnings", totalWarnings);
        payload.put("averageRiskScore", sessions.isEmpty() ? 0.0 : riskSum / sessions.size());
        payload.put("maxRiskScore", maxRisk);
        payload.put("statusCounts", statusCounts);
        payload.put("candidates", candidates);
        auditLogService.logEvent(
            reviewerEmail,
            null,
            "EVIDENCE",
            "ALL",
            "EVIDENCE_ALL_SUMMARY_ACCESS",
            null,
            Map.of("sessionCount", sessions.size(), "violationCount", logs.size()),
            null,
            null,
            "All assessment summary viewed");
        return payload;
    }

    @Retryable(retryFor = {
            SQLException.class,
            CannotAcquireLockException.class,
            PessimisticLockingFailureException.class
    }, maxAttempts = 3, backoff = @Backoff(delay = 500, multiplier = 2) // Wait 500ms, then 1000ms
    )

    @Transactional
    public ProctoringViolationDto reportViolation(ReportViolationRequest request, String sessionToken,
            String studentEmail) {
        if (request == null || request.getSessionId() == null || request.getSessionId().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "sessionId is required");
        }
        if (request.getViolationType() == null || request.getViolationType().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "violationType is required");
        }

        ProctoringSession session = findOwnedSessionForStudent(request.getSessionId(), studentEmail);
        validateSessionToken(session, sessionToken);
        if (!STRICT_MONITORING_STATUSES.contains(session.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Session is not in progress");
        }

        if (!shouldTrackViolation(session, request.getViolationType())) {
            return ProctoringViolationDto.builder()
                    .violationType(request.getViolationType())
                    .severity(ViolationSeverity.from(request.getSeverity()).name())
                    .confidence(request.getConfidence())
                    .details("Ignored by active proctoring policy")
                    .frameId(request.getFrameId())
                    .timestamp(LocalDateTime.now())
                    .studentId(session.getStudent().getUserId())
                    .studentName(session.getStudent().getFullName())
                    .build();
        }

        ProctoringViolation violation = ProctoringViolation.builder()
                .session(session)
                .violationType(request.getViolationType())
                .severity(ViolationSeverity.from(request.getSeverity()).name())
                .confidence(request.getConfidence())
                .details(request.getDetails())
                .frameId(request.getFrameId())
                .screenshotData(request.getScreenshotData() != null ? request.getScreenshotData()
                        : captureViolationScreenshot(session))
                .build();

        violation = violationRepository.save(violation);
        applyRiskAndCounters(session, violation.getViolationType(), violation.getSeverity());
        sessionRepository.save(session);

        ProctoringViolationDto dto = toDto(violation);
        publishViolationDetectedEvent(session, List.of(dto), "CLIENT");
        enforceImmediateTerminationOnDetectedViolations(session, List.of(dto), "CLIENT_VIOLATION_REPORTED");

        Map<String, Object> alertPayload = new HashMap<>();
        alertPayload.put("event", "ALERT");
        alertPayload.put("eventType", "VIOLATION_ALERT");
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
                alertPayload);
        publishSessionState(session, "VIOLATION_REPORTED");

        return dto;
    }

    @Transactional
    public ProctoringViolationDto reportViolationFromAi(ReportViolationRequest request) {
        if (request == null || request.getSessionId() == null || request.getSessionId().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "sessionId is required");
        }
        if (request.getViolationType() == null || request.getViolationType().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "violationType is required");
        }

        ProctoringSession session = sessionRepository.findBySessionId(request.getSessionId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        if (!STRICT_MONITORING_STATUSES.contains(session.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Session is not in progress");
        }

        if (!shouldTrackViolation(session, request.getViolationType())) {
            return ProctoringViolationDto.builder()
                    .violationType(request.getViolationType())
                    .severity(ViolationSeverity.from(request.getSeverity()).name())
                    .confidence(request.getConfidence())
                    .details("Ignored by active proctoring policy")
                    .frameId(request.getFrameId())
                    .timestamp(LocalDateTime.now())
                    .studentId(session.getStudent().getUserId())
                    .studentName(session.getStudent().getFullName())
                    .build();
        }

        ProctoringViolation violation = ProctoringViolation.builder()
                .session(session)
                .violationType(request.getViolationType())
                .severity(ViolationSeverity.from(request.getSeverity()).name())
                .confidence(request.getConfidence())
                .details(request.getDetails())
                .frameId(request.getFrameId())
                .screenshotData(request.getScreenshotData() != null ? request.getScreenshotData()
                        : captureViolationScreenshot(session))
                .build();

        violation = violationRepository.save(violation);
        applyRiskAndCounters(session, violation.getViolationType(), violation.getSeverity());
        sessionRepository.save(session);

        ProctoringViolationDto dto = toDto(violation);
        publishViolationDetectedEvent(session, List.of(dto), "AI_CALLBACK");
        enforceImmediateTerminationOnDetectedViolations(session, List.of(dto), "AI_VIOLATION_DETECTED");

        Map<String, Object> alertPayload = new HashMap<>();
        alertPayload.put("event", "ALERT");
        alertPayload.put("eventType", "VIOLATION_ALERT");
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
                alertPayload);
        publishSessionState(session, "VIOLATION_REPORTED");

        return dto;
    }

    @Transactional
    public Map<String, Object> reviewBlockedSession(String sessionId, ProctoringOverrideRequest request,
            String facultyEmail) {
        User faculty = findFacultyByEmail(facultyEmail);

        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));
        assertFacultyAccessToAssessment(session.getAssessment().getAssessmentId(), facultyEmail);

        String action = normalizePolicyReason(request != null ? request.getAction() : null);
        if (action == null) {
            action = "KEEP_BLOCKED";
        }
        String reason = request != null ? request.getReason() : null;
        if (reason == null || reason.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "reason is required for override actions");
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", session.getSessionId());
        payload.put("assessmentId", session.getAssessment().getAssessmentId());
        payload.put("studentId", session.getStudent().getUserId());
        payload.put("studentName", session.getStudent().getFullName());
        payload.put("action", action);
        payload.put("reviewedBy", faculty.getEmail());
        payload.put("reason", reason);
        payload.put("timestamp", LocalDateTime.now().toString());

        if ("ALLOW_REATTEMPT".equals(action)) {
            if (!ensureTwoPersonApproval(session, "OVERRIDE_ALLOW_REATTEMPT", facultyEmail, reason)) {
                payload.put("status", "PENDING_APPROVAL");
                payload.put("message", "Second approver required");
                return payload;
            }
            List<ProctoringSession> blockedSessions = sessionRepository
                    .findByAssessment_AssessmentIdOrderByStartedAtDesc(session.getAssessment().getAssessmentId())
                    .stream()
                    .filter(s -> Objects.equals(s.getStudent().getUserId(), session.getStudent().getUserId()))
                    .filter(this::isRejoinBlockedTermination)
                    .toList();

            for (ProctoringSession blocked : blockedSessions) {
                blocked.setRejectionReason("REATTEMPT_ALLOWED");
                sessionRepository.save(blocked);
            }

            // Mark the prior attempt as disclaimed WITHOUT deleting anything: its
            // result, submissions, violations, and booking history remain for the
            // audit trail (the old behavior deleted the result + submissions). The
            // next start/booking creates a FRESH attempt (new number, new frozen
            // question draw) linked via parentAttempt. Setting the slot back to
            // BOOKED lets the student start again while the window is open.
            Long assessId = session.getAssessment().getAssessmentId();
            Integer stuId = session.getStudent().getUserId();
            assessmentService.allowReattemptInvalidation(assessId, stuId);
            studentBookingRepository.findActiveBooking(stuId, assessId).stream().findFirst()
                    .ifPresent(booking -> {
                        booking.setStatus(StudentBooking.BookingStatus.BOOKED);
                        booking.setUpdatedAt(AssessmentSlotTimeUtil.nowDateTime());
                        studentBookingRepository.save(booking);
                    });

ProctoringViolation audit = ProctoringViolation.builder()
                .session(session)
                .violationType(ViolationTypes.REATTEMPT_ALLOWED)
                .severity(ViolationSeverity.LOW.name())
                .confidence(1.0)
                .details(reason == null || reason.isBlank() ? "Faculty allowed reattempt" : reason)
                .screenshotData(captureViolationScreenshot(session))
                .build();
            violationRepository.save(audit);

            Map<String, Object> notify = new HashMap<>();
            notify.put("event", "OVERRIDE_UPDATED");
            notify.put("eventType", "OVERRIDE_UPDATED");
            notify.put("legacyEvent", "OVERRIDE_DECISION_UPDATED");
            notify.put("decision", "ALLOW_REATTEMPT");
            notify.put("status", "REATTEMPT_ALLOWED");
            notify.put("rejoinAllowed", true);
            notify.put("blocked", false);
            notify.put("sessionLifecycleState", "ACTIVE");
            notify.put("overrideState", "ACTIVE");
            notify.putAll(payload);
            messagingTemplate.convertAndSend(
                    "/topic/proctoring/assessment/" + session.getAssessment().getAssessmentId() + "/alerts",
                    notify);
            messagingTemplate.convertAndSend(
                    "/topic/proctoring/session/" + session.getSessionId() + "/status",
                    notify);

            payload.put("blocked", false);
            payload.put("message", "Reattempt has been allowed by instructor review");
            auditLogService.logEvent(
                    facultyEmail,
                    faculty.getRole().name(),
                    "PROCTORING_SESSION",
                    session.getSessionId(),
                    "OVERRIDE_ALLOW_REATTEMPT",
                    Map.of("action", "ALLOW_REATTEMPT"),
                    Map.of("status", session.getStatus().name()),
                    null,
                    null,
                    reason);
            return payload;
        }

        if ("MARK_INVALID".equals(action) || "INVALIDATE".equals(action)) {
            if (!ensureTwoPersonApproval(session, "OVERRIDE_MARK_INVALID", facultyEmail, reason)) {
                payload.put("status", "PENDING_APPROVAL");
                payload.put("message", "Second approver required");
                return payload;
            }
            session.setStatus(ProctoringSession.SessionStatus.INVALIDATED);
            session.setEndedAt(LocalDateTime.now());
            session.setSessionTokenHash(null);
            session.setSessionTokenExpiresAt(null);
            session.setSessionTokenIssuedAt(null);
            sessionRepository.save(session);
            frameCacheService.removeSession(session.getSessionId());
            releaseAiSession(session);
            // Mirror the invalidation onto the attempt row so this attempt stops
            // counting against the attempt limit and a fresh attempt can be created
            // (history is preserved, never deleted).
            assessmentService.markAttemptInvalid(assessmentService.resolveStartableAttempt(
                    session.getAssessment().getAssessmentId(), session.getStudent().getUserId(), null));

            Map<String, Object> notify = new HashMap<>();
            notify.put("event", "OVERRIDE_UPDATED");
            notify.put("eventType", "OVERRIDE_UPDATED");
            notify.put("legacyEvent", "OVERRIDE_DECISION_UPDATED");
            notify.put("decision", "MARK_INVALID");
            notify.put("status", "INVALIDATED");
            notify.putAll(payload);
            messagingTemplate.convertAndSend(
                    "/topic/proctoring/session/" + session.getSessionId() + "/status",
                    notify);

            payload.put("blocked", true);
            payload.put("status", "INVALIDATED");
            payload.put("message", "Session marked invalid by instructor");
            auditLogService.logEvent(
                    facultyEmail,
                    faculty.getRole().name(),
                    "PROCTORING_SESSION",
                    session.getSessionId(),
                    "OVERRIDE_MARK_INVALID",
                    Map.of("action", "MARK_INVALID"),
                    Map.of("status", session.getStatus().name()),
                    null,
                    null,
                    reason);
            return payload;
        }

        ProctoringViolation audit = ProctoringViolation.builder()
                .session(session)
                .violationType(ViolationTypes.KEEP_BLOCKED)
                .severity(ViolationSeverity.MEDIUM.name())
                .confidence(1.0)
                .details(reason == null || reason.isBlank() ? "Instructor retained block" : reason)
                .screenshotData(captureViolationScreenshot(session))
                .build();
        violationRepository.save(audit);

        Map<String, Object> notify = new HashMap<>();
        notify.put("event", "OVERRIDE_UPDATED");
        notify.put("eventType", "OVERRIDE_UPDATED");
        notify.put("legacyEvent", "OVERRIDE_DECISION_UPDATED");
        notify.put("decision", "KEEP_BLOCKED");
        notify.putAll(payload);
        messagingTemplate.convertAndSend(
                "/topic/proctoring/assessment/" + session.getAssessment().getAssessmentId() + "/alerts",
                notify);

        payload.put("blocked", true);
        payload.put("message", "Student remains blocked pending/after instructor review");
        auditLogService.logEvent(
                facultyEmail,
                faculty.getRole().name(),
                "PROCTORING_SESSION",
                session.getSessionId(),
                "OVERRIDE_KEEP_BLOCKED",
                Map.of("action", "KEEP_BLOCKED"),
                Map.of("status", session.getStatus().name()),
                null,
                null,
                reason);
        return payload;
    }

    // ─── Frame Cache Methods (Faculty Live Feed) ──────────────────────

    public Map<String, String> getLatestWebcamFrame(String sessionId, String instructorEmail) {
        findFacultyByEmail(instructorEmail);

        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));
        assertFacultyAccessToAssessment(session.getAssessment().getAssessmentId(), instructorEmail);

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
    public Map<String, Object> warnStudent(String sessionId, String message, String instructorEmail) {
        findFacultyByEmail(instructorEmail);

        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));
        assertFacultyAccessToAssessment(session.getAssessment().getAssessmentId(), instructorEmail);

        ProctoringViolation warning = ProctoringViolation.builder()
                .session(session)
                .violationType(ViolationTypes.WARNING_INSTRUCTOR_MESSAGE)
                .severity(ViolationSeverity.LOW.name())
                .confidence(1.0)
                .details(message)
                .screenshotData(captureViolationScreenshot(session))
                .build();
        warning = violationRepository.save(warning);
        applyRiskAndCounters(session, warning.getViolationType(), warning.getSeverity());
        sessionRepository.save(session);
        ProctoringViolationDto warningDto = toDto(warning);

        Map<String, Object> payload = new HashMap<>();
        payload.put("event", "WARNING");
        payload.put("eventType", "SESSION_WARNING");
        payload.put("sessionId", session.getSessionId());
        payload.put("message", message);
        payload.put("warning", warningDto);
        payload.put("totalWarnings", session.getTotalWarnings());
        payload.put("totalViolations", session.getTotalViolations());
        payload.put("riskScore", session.getRiskScore());
        payload.put("at", LocalDateTime.now().toString());
        payload.put("timestamp", LocalDateTime.now().toString());

        // Publish to session status topic (student receives this)
        messagingTemplate.convertAndSend(
                "/topic/proctoring/session/" + session.getSessionId() + "/status",
                payload);

        // Publish to assessment live + alerts topics so instructor dashboard
        // receives real-time warning updates without waiting for the next poll.
        try {
            String liveTopic = "/topic/proctoring/assessment/" + session.getAssessment().getAssessmentId() + "/live";
            String alertsTopic = "/topic/proctoring/assessment/" + session.getAssessment().getAssessmentId() + "/alerts";
            messagingTemplate.convertAndSend(liveTopic, payload);
            messagingTemplate.convertAndSend(alertsTopic, payload);
        } catch (RuntimeException ex) {
            log.warn("Failed to publish warning to assessment topics for session {}: {}",
                    session.getSessionId(), ex.getMessage());
        }

        return payload;
    }

    @Transactional
    public Map<String, Object> flagSession(String sessionId, String reason, String facultyEmail) {
        User faculty = findFacultyByEmail(facultyEmail);

        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));
        assertFacultyAccessToAssessment(session.getAssessment().getAssessmentId(), facultyEmail);

        session.setFlagged(true);
        session.setFlagReason(reason);
        session.setFlaggedBy(faculty);
        session.setFlaggedAt(LocalDateTime.now());
        sessionRepository.save(session);
        publishSessionState(session, "FLAGGED");

        // Surface the flag to the student during the assessment: an explicit, readable
        // message pushed to the session status topic so the SecureAssessmentPage banner
        // shows it (a generic session-state publish alone is invisible to the student).
        String flagMessage = "You have been flagged by the instructor"
                + (reason == null || reason.isBlank() ? "" : ": " + reason);
        Map<String, Object> studentNotice = new HashMap<>();
        studentNotice.put("event", "FLAGGED");
        studentNotice.put("eventType", "SESSION_FLAGGED");
        studentNotice.put("sessionId", session.getSessionId());
        studentNotice.put("assessmentId", session.getAssessment().getAssessmentId());
        studentNotice.put("studentId", session.getStudent().getUserId());
        studentNotice.put("message", flagMessage);
        studentNotice.put("flagReason", reason);
        studentNotice.put("flagged", true);
        studentNotice.put("timestamp", LocalDateTime.now().toString());
        messagingTemplate.convertAndSend(
                "/topic/proctoring/session/" + session.getSessionId() + "/status",
                studentNotice);

        Map<String, Object> result = new HashMap<>();
        result.put("sessionId", session.getSessionId());
        result.put("flagged", true);
        result.put("flagReason", reason);
        result.put("flaggedAt", session.getFlaggedAt().toString());
        result.put("message", flagMessage);
        return result;
    }

    @Transactional
    public Map<String, Object> markInvalid(String sessionId, String facultyEmail) {
        findFacultyByEmail(facultyEmail);

        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));
        assertFacultyAccessToAssessment(session.getAssessment().getAssessmentId(), facultyEmail);

        if (!ensureTwoPersonApproval(session, "MARK_INVALID", facultyEmail, "Mark invalid")) {
            return Map.of(
                    "sessionId", session.getSessionId(),
                    "status", "PENDING_APPROVAL",
                    "message", "Second approver required");
        }

        String beforeStatus = session.getStatus().name();
        session.setStatus(ProctoringSession.SessionStatus.INVALIDATED);
        session.setEndedAt(LocalDateTime.now());
        session.setSessionTokenHash(null);
        session.setSessionTokenExpiresAt(null);
session.setSessionTokenIssuedAt(null);
            sessionRepository.save(session);
            frameCacheService.removeSession(session.getSessionId());
            releaseAiSession(session);
            publishSessionState(session, "INVALIDATED");

        auditLogService.logEvent(
                facultyEmail,
                null,
                "PROCTORING_SESSION",
                session.getSessionId(),
                "MARK_INVALID",
                Map.of("status", beforeStatus),
                Map.of("status", session.getStatus().name()),
                null,
                null,
                "Mark invalid");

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
                .screenshotData(violation.getScreenshotData())
                .timestamp(violation.getDetectedAt())
                .studentId(violation.getSession().getStudent().getUserId())
                .studentName(violation.getSession().getStudent().getFullName())
                .build();
    }

    /**
     * Safety-net webcam health check. Marks a session's webcam as disconnected
     * when no AI frame has been received for {@value #WEBCAM_STALE_THRESHOLD_SECONDS}s,
     * and recovers automatically when frames resume. Records a single
     * CAMERA_DISCONNECTED violation per disconnect episode.
     */
    @Transactional
    public ProctoringSession enforceWebcamStaleness(ProctoringSession session) {
        if (session == null
                || (session.getStatus() != ProctoringSession.SessionStatus.IN_PROGRESS
                        && session.getStatus() != ProctoringSession.SessionStatus.RECONNECTED)) {
            return session;
        }
        Map<String, Object> policy = resolveSessionPolicy(session);
        boolean webcamMonitoring = policyFlag(policy, "webcamMonitoring", true);
        boolean aiProctoring = policyFlag(policy, "aiProctoring", true);
        if (!webcamMonitoring || !aiProctoring) {
            return session;
        }
        LocalDateTime lastFrameAt = session.getLastFrameAt();
        if (lastFrameAt == null) {
            return session;
        }
        LocalDateTime now = LocalDateTime.now();
        long staleSeconds = java.time.Duration.between(lastFrameAt, now).getSeconds();
        boolean stale = staleSeconds > WEBCAM_STALE_THRESHOLD_SECONDS;

        if (stale && Boolean.TRUE.equals(session.getWebcamReady())) {
            if (lastWebcamDisconnectAt.putIfAbsent(session.getSessionId(), now) == null) {
                session.setWebcamReady(false);
                session = recordMediaViolation(session, "CAMERA_DISCONNECTED", "Camera feed stopped updating");
                publishSessionState(session, "MEDIA_UPDATED");
            }
        } else if (!stale && !Boolean.TRUE.equals(session.getWebcamReady())) {
            lastWebcamDisconnectAt.remove(session.getSessionId());
            session.setWebcamReady(true);
            session = sessionRepository.save(session);
            publishSessionState(session, "MEDIA_UPDATED");
        }
        return session;
    }

    private ProctoringSession recordMediaViolation(ProctoringSession session, String violationType, String details) {
        ProctoringViolation violation = ProctoringViolation.builder()
                .session(session)
                .violationType(violationType)
                .severity(ViolationSeverity.MEDIUM.name())
                .confidence(1.0)
                .details(details)
                .screenshotData(captureViolationScreenshot(session))
                .build();
        violation = violationRepository.save(violation);
        ProctoringViolationDto dto = toDto(violation);
        applyRiskAndCounters(session, violationType, ViolationSeverity.MEDIUM.name());
        enforceImmediateTerminationOnDetectedViolations(session, List.of(dto), "CLIENT_VIOLATION_REPORTED");
        return sessionRepository.save(session);
    }

    private ProctoringSession findAnalyzableSession(String sessionId, String sessionToken, String studentEmail) {
        ProctoringSession session = validateSessionOwnership(sessionId, studentEmail);

        validateSessionToken(session, sessionToken);
        boolean active = session.getStatus() == ProctoringSession.SessionStatus.IN_PROGRESS
                || session.getStatus() == ProctoringSession.SessionStatus.RECONNECTED;
        if (!active) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Session is not in progress");
        }
        refreshSessionTokenExpiry(session);
        return session;
    }

    /**
     * Rolls the session-token expiry forward while the student is active. The
     * token STRING is unchanged (client keeps the same sessionStorage value);
     * only the server-side deadline is extended, so a student who is actively
     * sending frames/heartbeats can never be kicked mid-exam by a 20-minute TTL.
     * The window is extended once the deadline is less than 25% of the TTL away,
     * so this performs a bounded number of DB writes per session.
     */
    private void refreshSessionTokenExpiry(ProctoringSession session) {
        if (session.getSessionTokenExpiresAt() == null) {
            return;
        }
        long remainingMillis = java.time.Duration.between(LocalDateTime.now(), session.getSessionTokenExpiresAt())
                .toMillis();
        if (remainingMillis < sessionTokenTtlMinutes * 60_000L / 4L) {
            session.setSessionTokenExpiresAt(LocalDateTime.now().plusMinutes(sessionTokenTtlMinutes));
        }
    }

    @Transactional
    public Map<String, Object> heartbeat(String sessionId, String sessionToken, HeartbeatRequest request,
            String studentEmail) {
        ProctoringSession session = validateSessionOwnership(sessionId, studentEmail);
        validateSessionToken(session, sessionToken);
        if (session.getStatus() != ProctoringSession.SessionStatus.IN_PROGRESS
                && session.getStatus() != ProctoringSession.SessionStatus.RECONNECTED
                && session.getStatus() != ProctoringSession.SessionStatus.APPROVED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Session is not active");
        }

        Map<String, Object> policy = resolveSessionPolicy(session);
        int heartbeatLimitSeconds = policyInt(policy, "heartbeatTimeoutSeconds", (int) heartbeatTimeoutSeconds);
        boolean disconnectAutoSubmit = policyFlag(policy, "disconnectAutoSubmit", true);

        LocalDateTime now = LocalDateTime.now();
        if (session.getLastHeartbeatAt() != null) {
            // Non-AI sessions auto-approve and pre-stamp lastHeartbeatAt at creation
            // time, so the FIRST real heartbeat would otherwise measure its gap
            // against the approval instant and could exceed heartbeatTimeoutSeconds
            // on a slow machine/network — falsely terminating + auto-submitting an
            // empty attempt. A pre-stamped value sits within a couple seconds of
            // approvedAt; a real client heartbeat never does. Skip the inactivity
            // check for that first heartbeat.
            boolean preStampedFirstHeartbeat = session.getApprovedAt() != null
                    && java.time.Duration.between(session.getApprovedAt(), session.getLastHeartbeatAt()).abs().getSeconds() <= 2L;
            long gapSeconds = java.time.Duration.between(session.getLastHeartbeatAt(), now).getSeconds();
            if (!preStampedFirstHeartbeat && gapSeconds > heartbeatLimitSeconds && disconnectAutoSubmit) {
                session = terminateSessionWithReason(
                        session,
                        "INACTIVITY_TIMEOUT",
                        "TERMINATED_INACTIVITY_TIMEOUT");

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
        if ("INACTIVE".equals(normalizedDeviceState) && disconnectAutoSubmit) {
            session = terminateSessionWithReason(
                    session,
                    "INACTIVITY_TIMEOUT",
                    "TERMINATED_DEVICE_INACTIVE");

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

        refreshSessionTokenExpiry(session);
        session.setLastHeartbeatAt(now);
        sessionRepository.save(session);
        // Keep the AI capacity lease fresh so the reconcile sweep (idle timeout)
        // never mistakes a live exam for an abandoned one.
        if (isAiMonitoringEnabled(session)) {
            try {
                aiCapacityService.touchLease(session.getSessionId());
            } catch (Exception ex) {
                log.debug("AI lease touch failed for {}: {}", session.getSessionId(), ex.getMessage());
            }
        }
        publishSessionState(session, "HEARTBEAT");

        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", session.getSessionId());
        payload.put("status", session.getStatus().name());
        payload.put("lastHeartbeatAt", session.getLastHeartbeatAt());
        payload.put("reconnectedAt", session.getReconnectedAt());
        payload.put("rejectionReason", session.getRejectionReason());
        payload.put("clientTimestamp", request != null ? request.getClientTimestamp() : null);
        payload.put("networkState", request != null ? request.getNetworkState() : null);
        payload.put("deviceState", request != null ? request.getDeviceState() : null);
        payload.put("heartbeatTimeoutSeconds", heartbeatLimitSeconds);
        payload.put("disconnectAutoSubmit", disconnectAutoSubmit);
        return payload;
    }

    private void terminateAnyActiveStudentSession(Long assessmentId, Integer studentId) {
        List<ProctoringSession> existingSessions = sessionRepository
                .findByAssessment_AssessmentIdOrderByStartedAtDesc(assessmentId)
                .stream()
                .filter(s -> Objects.equals(s.getStudent().getUserId(), studentId))
                .filter(s -> s.getStatus() == ProctoringSession.SessionStatus.PENDING_APPROVAL
                        || s.getStatus() == ProctoringSession.SessionStatus.APPROVED
                        || s.getStatus() == ProctoringSession.SessionStatus.IN_PROGRESS
                        || s.getStatus() == ProctoringSession.SessionStatus.RECONNECTED)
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
            releaseAiSession(existing);
            publishSessionState(existing, "TERMINATED");
        }
    }

    private void enforceNoRejoinAfterViolationTermination(Long assessmentId, Integer studentId) {
        boolean blocked = sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(assessmentId)
                .stream()
                .filter(s -> Objects.equals(s.getStudent().getUserId(), studentId))
                .anyMatch(this::isRejoinBlockedTermination);

        if (blocked) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Your assessment session was ended by an instructor. A reattempt must be granted before you can start again.");
        }
    }

    private void enforceImmediateTerminationOnDetectedViolations(
            ProctoringSession session,
            List<ProctoringViolationDto> detectedViolations,
            String terminationReason) {
        if (session == null || detectedViolations == null || detectedViolations.isEmpty()) {
            return;
        }

        if (!STRICT_MONITORING_STATUSES.contains(session.getStatus())) {
            return;
        }

        Map<String, Object> policy = resolveSessionPolicy(session);
        boolean autoTerminate = policyFlag(policy, "autoTerminate", true);
        if (!autoTerminate) {
            return;
        }

        int maxViolationLimit = policyInt(policy, "maxViolationLimit", DEFAULT_MAX_VIOLATION_LIMIT);
        int currentViolations = session.getTotalViolations() == null ? 0 : session.getTotalViolations();

        boolean hasCriticalViolation = detectedViolations.stream()
                .anyMatch(v -> {
                    String severity = String.valueOf(v.getSeverity()).toUpperCase(Locale.ROOT);
                    return "CRITICAL".equals(severity) || "HIGH".equals(severity);
                });

        if (!hasCriticalViolation) {
            return;
        }

        // CRITICAL violations terminate immediately regardless of count.
        // HIGH violations require reaching the configured maxViolationLimit.
        boolean hasCriticalSeverity = detectedViolations.stream()
                .anyMatch(v -> "CRITICAL".equals(
                        String.valueOf(v.getSeverity()).toUpperCase(Locale.ROOT)));
        if (!hasCriticalSeverity && currentViolations < maxViolationLimit) {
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

    private boolean isRejoinBlockedTermination(ProctoringSession session) {
        if (session == null) {
            return false;
        }

        String normalized = normalizePolicyReason(session.getRejectionReason());

        // If the instructor has explicitly allowed a rejoin or a reattempt, the
        // terminal session never locks the student out.
        if (INSTRUCTOR_REJOIN_ALLOWED_REASON.equalsIgnoreCase(normalized)
                || REATTEMPT_ALLOWED_REASON.equalsIgnoreCase(normalized)) {
            return false;
        }

        // A REJECTED session is always an instructor rejection (the only place
        // status is set to REJECTED is rejectSession). It must lock the student
        // out by default until reattempt is granted.
        if (session.getStatus() == ProctoringSession.SessionStatus.REJECTED) {
            return true;
        }

        // An instructor TERMINATED session without a recorded reason locks the
        // student out by default. Otherwise only configured rejoin-blocking
        // termination reasons lock the student out (e.g. NEW_SESSION_STARTED from
        // single-device enforcement is intentionally non-blocking).
        if (session.getStatus() == ProctoringSession.SessionStatus.TERMINATED) {
            if (normalized == null) return true;
            return REJOIN_BLOCK_TERMINATION_REASONS.contains(normalized);
        }

        // Non-terminal statuses: block only when a rejoin-blocking reason is present.
        return normalized != null && REJOIN_BLOCK_TERMINATION_REASONS.contains(normalized);
    }

    @Transactional(readOnly = true)
    public boolean isStudentBlockedForAssessment(Long assessmentId, String studentEmail) {
        if (assessmentId == null || studentEmail == null) return false;
        User student = findStudentByEmail(studentEmail);
        Integer studentId = student.getUserId();
        return sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(assessmentId)
                .stream()
                .filter(s -> Objects.equals(s.getStudent().getUserId(), studentId))
                .anyMatch(this::isRejoinBlockedTermination);
    }

    private ProctoringSession terminateSessionWithReason(ProctoringSession session, String reason, String event) {
        if (!ACTIVE_ENFORCEABLE_STATUSES.contains(session.getStatus())) {
            return session;
        }

        String normalizedReason = normalizePolicyReason(reason);
        session.setStatus(ProctoringSession.SessionStatus.TERMINATED);
        session.setEndedAt(LocalDateTime.now());
        session.setSessionTokenHash(null);
        session.setSessionTokenIssuedAt(null);
        session.setSessionTokenExpiresAt(null);
        if (normalizedReason != null && !normalizedReason.isBlank()) {
            session.setRejectionReason(normalizedReason);
        }

        appendTerminationReasonViolation(session, normalizedReason);
        session = sessionRepository.save(session);
        frameCacheService.removeSession(session.getSessionId());
        releaseAiSession(session);

        // Mark the associated attempt as TERMINATED so the student cannot restart
        // it and the attempt is properly locked in the lifecycle. Only non-terminal
        // attempts are updated — COMPLETED/INVALIDATED/ABANDONED/EXPIRED/TERMINATED
        // attempts are immutable.
        try {
            AssessmentAttempt termAttempt = attemptRepository
                    .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                            session.getAssessment().getAssessmentId(), session.getStudent().getUserId())
                    .orElse(null);
            if (termAttempt != null
                    && termAttempt.getStatus() != AssessmentAttempt.AttemptStatus.TERMINATED
                    && termAttempt.getStatus() != AssessmentAttempt.AttemptStatus.COMPLETED
                    && termAttempt.getStatus() != AssessmentAttempt.AttemptStatus.INVALIDATED
                    && termAttempt.getStatus() != AssessmentAttempt.AttemptStatus.ABANDONED
                    && termAttempt.getStatus() != AssessmentAttempt.AttemptStatus.EXPIRED) {
                termAttempt.setStatus(AssessmentAttempt.AttemptStatus.TERMINATED);
                attemptRepository.save(termAttempt);
            }
        } catch (Exception ex) {
            log.warn("Failed to mark attempt as TERMINATED for session {}: {}",
                    session.getSessionId(), ex.getMessage());
        }

        autoSubmitIfConfigured(session, normalizedReason);

        // Cancel any active execution jobs for this student on this assessment
        // to free up pool resources immediately (Section 15/19: Proctoring + Failure Recovery)
        try {
            Long assessmentId = session.getAssessment() != null ? session.getAssessment().getAssessmentId() : null;
            Integer studentId = session.getStudent() != null ? session.getStudent().getUserId() : null;
            if (assessmentId != null && studentId != null) {
                executionSchedulerService.cancelJobsForStudentOnAssessment(assessmentId, studentId);
            }
        } catch (Exception ex) {
            log.debug("Failed to cancel execution jobs on session termination: {}", ex.getMessage());
        }

        Map<String, Object> terminationPayload = new HashMap<>();
        terminationPayload.put("event", "SESSION_TERMINATED");
        terminationPayload.put("eventType", "SESSION_TERMINATED");
        terminationPayload.put("sessionId", session.getSessionId());
        terminationPayload.put("assessmentId", session.getAssessment().getAssessmentId());
        terminationPayload.put("reason", session.getRejectionReason());
        terminationPayload.put("totalViolations", session.getTotalViolations());
        terminationPayload.put("totalWarnings", session.getTotalWarnings());
        terminationPayload.put("riskScore", session.getRiskScore());
        terminationPayload.put("timestamp", LocalDateTime.now().toString());
        messagingTemplate.convertAndSend(
                "/topic/proctoring/session/" + session.getSessionId() + "/status",
                terminationPayload);

        if (REJOIN_BLOCK_TERMINATION_REASONS.contains(normalizedReason)) {
            Map<String, Object> blockedPayload = new HashMap<>();
            blockedPayload.put("event", "SESSION_BLOCKED");
            blockedPayload.put("eventType", "SESSION_BLOCKED");
            blockedPayload.put("legacyEvent", "STUDENT_BLOCKED");
            blockedPayload.put("sessionId", session.getSessionId());
            blockedPayload.put("assessmentId", session.getAssessment().getAssessmentId());
            blockedPayload.put("studentId", session.getStudent().getUserId());
            blockedPayload.put("studentName", session.getStudent().getFullName());
            blockedPayload.put("reason", normalizedReason);
            blockedPayload.put("status", session.getStatus().name());
            blockedPayload.put("timestamp", LocalDateTime.now().toString());

            messagingTemplate.convertAndSend(
                    "/topic/proctoring/session/" + session.getSessionId() + "/status",
                    blockedPayload);
            messagingTemplate.convertAndSend(
                    "/topic/proctoring/assessment/" + session.getAssessment().getAssessmentId() + "/alerts",
                    blockedPayload);

            Map<String, Object> instructorAction = new HashMap<>();
            instructorAction.put("event", "REATTEMPT_REQUESTED");
            instructorAction.put("eventType", "REATTEMPT_REQUESTED");
            instructorAction.put("legacyEvent", "INSTRUCTOR_OVERRIDE_REQUIRED");
            instructorAction.put("sessionId", session.getSessionId());
            instructorAction.put("assessmentId", session.getAssessment().getAssessmentId());
            instructorAction.put("studentId", session.getStudent().getUserId());
            instructorAction.put("studentName", session.getStudent().getFullName());
            instructorAction.put("reason", normalizedReason);
            instructorAction.put("timestamp", LocalDateTime.now().toString());
            messagingTemplate.convertAndSend(
                    "/topic/proctoring/assessment/" + session.getAssessment().getAssessmentId() + "/alerts",
                    instructorAction);
        }

        publishSessionState(session, event);
        return session;
    }

    private void autoSubmitIfConfigured(ProctoringSession session, String normalizedReason) {
        if (session == null || !AUTO_SUBMIT_TERMINATION_REASONS.contains(normalizedReason)) {
            return;
        }

        Map<String, Object> policy = resolveSessionPolicy(session);
        boolean disconnectAutoSubmit = policyFlag(policy, "disconnectAutoSubmit", true);
        if (!disconnectAutoSubmit) {
            return;
        }

        try {
            // Run on the async executor so the docker marked-sheet evaluation
            // (up to 120s) never blocks this caller's transaction or connection.
            assessmentService.finishAssessmentAsync(
                    session.getAssessment().getAssessmentId(),
                    session.getStudent().getUserId());
        } catch (Exception ex) {
            log.warn(
                    "Failed to auto-submit assessment {} for student {} after session termination {}",
                    session.getAssessment().getAssessmentId(),
                    session.getStudent().getUserId(),
                    normalizedReason,
                    ex);
        }
    }

    private void publishViolationDetectedEvent(ProctoringSession session, List<ProctoringViolationDto> violations,
            String source) {
        if (session == null || violations == null || violations.isEmpty()) {
            return;
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("event", "VIOLATION_DETECTED");
        payload.put("eventType", "VIOLATION_DETECTED");
        payload.put("sessionId", session.getSessionId());
        payload.put("assessmentId", session.getAssessment().getAssessmentId());
        payload.put("studentId", session.getStudent().getUserId());
        payload.put("studentName", session.getStudent().getFullName());
        payload.put("source", source);
        payload.put("violations", violations);
        payload.put("totalViolations", session.getTotalViolations());
        payload.put("totalWarnings", session.getTotalWarnings());
        payload.put("riskScore", session.getRiskScore());
        payload.put("timestamp", LocalDateTime.now().toString());

        messagingTemplate.convertAndSend(
                "/topic/proctoring/session/" + session.getSessionId() + "/status",
                payload);
        messagingTemplate.convertAndSend(
                "/topic/proctoring/assessment/" + session.getAssessment().getAssessmentId() + "/alerts",
                payload);
    }

    private void appendTerminationReasonViolation(ProctoringSession session, String normalizedReason) {
        if (normalizedReason == null || !INSTRUCTOR_VISIBLE_TERMINATION_REASONS.contains(normalizedReason)) {
            return;
        }

        ProctoringViolation violation = ProctoringViolation.builder()
                .session(session)
                .violationType(normalizedReason)
                .severity(ViolationSeverity.HIGH.name())
                .confidence(1.0)
                .details("Session terminated due to violation: " + normalizedReason)
                .screenshotData(captureViolationScreenshot(session))
                .build();

        violationRepository.save(violation);
        applyRiskAndCounters(session, normalizedReason, ViolationSeverity.HIGH.name());
    }

    private User findFacultyByEmail(String instructorEmail) {
        if (instructorEmail == null || instructorEmail.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Instructor identity is required");
        }

        User faculty = userRepository.findByEmail(instructorEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instructor user not found"));

        if (faculty.getRole() != User.Role.INSTRUCTOR
                && faculty.getRole() != User.Role.ADMIN) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only instructor or admin can review session requests");
        }
        return faculty;
    }

    private void assertFacultyAccessToAssessment(Long assessmentId, String instructorEmail) {
        User faculty = findFacultyByEmail(instructorEmail);
        if (faculty.getRole() == User.Role.ADMIN) {
            return;
        }
        if (faculty.getRole() == User.Role.INSTRUCTOR) {
            authorizationPolicyService.assertAssessmentOwner(assessmentId, instructorEmail);
            return;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Instructor access required");
    }

    private boolean ensureTwoPersonApproval(ProctoringSession session, String actionType, String requestedBy,
            String justification) {
        if (!twoPersonApprovalEnabled) {
            return true;
        }

        Optional<ProctoringActionApproval> pending = actionApprovalRepository
                .findTopBySessionIdAndActionTypeAndStatusOrderByRequestedAtDesc(
                        session.getSessionId(),
                        actionType,
                        "PENDING");

        if (pending.isEmpty()) {
            ProctoringActionApproval approval = ProctoringActionApproval.builder()
                    .sessionId(session.getSessionId())
                    .assessmentId(session.getAssessment().getAssessmentId())
                    .actionType(actionType)
                    .requestedBy(requestedBy)
                    .status("PENDING")
                    .justification(justification)
                    .requestedAt(LocalDateTime.now())
                    .build();
            actionApprovalRepository.save(approval);
            auditLogService.logEvent(
                    requestedBy,
                    null,
                    "PROCTORING_ACTION",
                    session.getSessionId(),
                    "APPROVAL_REQUESTED",
                    Map.of("action", actionType),
                    Map.of("status", "PENDING"),
                    null,
                    null,
                    justification);
            return false;
        }

        ProctoringActionApproval approval = pending.get();
        if (approval.getRequestedBy() != null && approval.getRequestedBy().equalsIgnoreCase(requestedBy)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Second approver required for this action");
        }

        approval.setApprovedBy(requestedBy);
        approval.setApprovedAt(LocalDateTime.now());
        approval.setStatus("APPROVED");
        actionApprovalRepository.save(approval);
        auditLogService.logEvent(
                requestedBy,
                null,
                "PROCTORING_ACTION",
                session.getSessionId(),
                "APPROVAL_GRANTED",
                Map.of("action", actionType),
                Map.of("status", "APPROVED"),
                null,
                null,
                justification);
        return true;
    }

    private Map<String, Object> toSessionPayload(ProctoringSession session, String event) {
        Map<String, Object> payload = new HashMap<>();
        Map<String, Object> monitoringPolicy = buildMonitoringPolicyPayload(session);
        String rejectionReason = session.getRejectionReason();
        boolean blocked = isRejoinBlockedTermination(session);

        payload.put("event", event);
        payload.put("eventType", "SESSION_STATUS_CHANGE");
        payload.put("sessionId", session.getSessionId());
        payload.put("assessmentId", session.getAssessment().getAssessmentId());
        payload.put("assessmentTitle", session.getAssessment().getTitle());
        payload.put("studentId", session.getStudent().getUserId());
        payload.put("studentName", session.getStudent().getFullName());
        payload.put("studentEmail", session.getStudent().getEmail());
        // Remaining exam minutes as computed server-side (capped by slot end).
        // Lets a refreshed exam page restore the true countdown instead of
        // restarting from the full assessment duration. Computed only for the
        // student-facing payloads (not the instructor monitor's hot polling
        // path) to avoid a slot lookup per session on every monitor refresh.
        if ("STATUS".equals(event) || "MY_ACTIVE".equals(event)) {
            payload.put("remainingMinutes", computeRemainingMinutes(session));
        }
        payload.put("status", session.getStatus() == null ? "UNKNOWN" : session.getStatus().name());
        payload.put("approvalStatus",
                session.getApprovalStatus() == null ? "UNKNOWN" : session.getApprovalStatus().name());
        payload.put("webcamReady", Boolean.TRUE.equals(session.getWebcamReady()));
        payload.put("screenReady", Boolean.TRUE.equals(session.getScreenReady()));
        // Identity verification completed at exam start (a reference face was
        // registered against the student's profile photo). Only meaningful for
        // AI-proctored sessions; non-AI sessions do not perform face matching.
        payload.put("identityVerified", isAiMonitoringEnabled(session)
                && session.getReferenceEmbedding() != null
                && !session.getReferenceEmbedding().isBlank());
        payload.put("totalViolations", session.getTotalViolations() == null ? 0 : session.getTotalViolations());
        payload.put("totalWarnings", session.getTotalWarnings() == null ? 0 : session.getTotalWarnings());
        payload.put("riskScore", session.getRiskScore() == null ? 0.0 : session.getRiskScore());
        payload.put("tabSwitchCount", session.getTabSwitchCount() == null ? 0 : session.getTabSwitchCount());
        payload.put("policyVersion", session.getPolicyVersion());
        payload.put("deviceHash", session.getDeviceHash());
        payload.put("userAgent", session.getUserAgent());
        payload.put("devicePlatform", session.getDevicePlatform());
        payload.put("screenResolution", session.getScreenResolution());
        payload.put("timezone", session.getTimezone());
        payload.put("ipAddress", session.getIpAddress());
        payload.put("startedAt", session.getStartedAt());
        payload.put("approvedAt", session.getApprovedAt());
        payload.put("rejectedAt", session.getRejectedAt());
        payload.put("terminationReason", rejectionReason);
        payload.put("lastFrameAt", session.getLastFrameAt());
        payload.put("lastHeartbeatAt", session.getLastHeartbeatAt());
        payload.put("reconnectedAt", session.getReconnectedAt());
        payload.put("rejectionReason", rejectionReason);
        payload.put("flagged", session.getFlagged());
        payload.put("flagReason", session.getFlagReason());
        payload.put("flaggedAt", session.getFlaggedAt());
        payload.put("blocked", blocked);
        payload.put("sessionLifecycleState", blocked ? "BLOCKED" : "ACTIVE");
        payload.put("overrideState", blocked ? "OVERRIDE_PENDING" : "ACTIVE");
        payload.putAll(monitoringPolicy);
        payload.put("policy", monitoringPolicy);
        payload.put("timestamp", LocalDateTime.now().toString());
        return payload;
    }

    /**
     * Server-side remaining exam minutes for a session: the assessment duration
     * minus elapsed time, additionally capped by the remaining slot window so a
     * late-starting student cannot exceed their booked slot.
     */
    private long computeRemainingMinutes(ProctoringSession session) {
        if (session == null || session.getAssessment() == null) {
            return 0;
        }
        Assessment assessment = session.getAssessment();

        // Prefer the attempt's effective deadline (includes any time extensions)
        // over the raw assessment duration. The effective deadline is the
        // server-authoritative deadline that the student sees on their timer.
        AssessmentAttempt attempt = session.getAttempt();
        if (attempt == null && session.getStudent() != null) {
            try {
                attempt = attemptRepository
                        .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                                assessment.getAssessmentId(), session.getStudent().getUserId())
                        .orElse(null);
            } catch (Exception e) {
                log.warn("Could not resolve attempt for session {}: {}", session.getSessionId(), e.getMessage());
            }
        }

        LocalDateTime effectiveDeadline = (attempt != null && attempt.getEffectiveDeadlineAt() != null)
                ? attempt.getEffectiveDeadlineAt()
                : null;

        if (effectiveDeadline != null) {
            // Server-authoritative: remaining time is effectiveDeadline - now.
            // This respects any granted extensions and caps at the slot window
            // (below) for determinism.
            long remainingFromDeadline = Duration.between(LocalDateTime.now(), effectiveDeadline).toMinutes();
            return Math.max(0, remainingFromDeadline);
        }

        // Fallback: compute from assessment duration + slot window
        int durationMinutes = assessment.getDurationMinutes() != null && assessment.getDurationMinutes() > 0
                ? assessment.getDurationMinutes() : 60;
        long remaining = durationMinutes;
        if (session.getStartedAt() != null) {
            long elapsedMinutes = Duration.between(session.getStartedAt(), LocalDateTime.now()).toMinutes();
            remaining = durationMinutes - Math.max(0, elapsedMinutes);
        }
        try {
            StudentBooking hbBooking = studentBookingRepository
                    .findActiveBooking(session.getStudent().getUserId(), assessment.getAssessmentId())
                    .stream().findFirst().orElse(null);
            if (hbBooking != null && hbBooking.getSlot() != null) {
                long remainingSlotMinutes = Duration.between(AssessmentSlotTimeUtil.nowDateTime(), hbBooking.getSlot().getEndDateTime()).toMinutes();
                remaining = Math.min(remaining, Math.max(1, remainingSlotMinutes));
            }
        } catch (Exception e) {
            log.warn("Could not compute remaining minutes for session {}: {}", session.getSessionId(), e.getMessage());
        }
        return Math.max(0, remaining);
    }

    private void publishSessionState(ProctoringSession session, String event) {
        Map<String, Object> payload = toSessionPayload(session, event);
        Long assessmentId = session.getAssessment() != null
                ? session.getAssessment().getAssessmentId()
                : null;
        try {
            messagingTemplate.convertAndSend(
                    "/topic/proctoring/session/" + session.getSessionId() + "/status",
                    payload);
            if (assessmentId != null) {
                messagingTemplate.convertAndSend(
                        "/topic/proctoring/assessment/" + assessmentId + "/pending",
                        payload);
                messagingTemplate.convertAndSend(
                        "/topic/proctoring/assessment/" + assessmentId + "/live",
                        payload);
                messagingTemplate.convertAndSend(
                        "/topic/proctoring/assessment/" + assessmentId + "/alerts",
                        payload);
            }
        } catch (RuntimeException ex) {
            log.warn(
                    "Failed to publish proctoring event '{}' for session {} (assessment {}): {}",
                    event,
                    session.getSessionId(),
                    assessmentId,
                    ex.getMessage());
        }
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

        Exception lastError = null;
        boolean aiReseeded = false;

        for (int attempt = 1; attempt <= AI_ANALYZE_MAX_RETRIES; attempt++) {
            try {
                Map<String, Object> response = aiProctoringGateway.analyzeFrame(payload);
                if (response == null || response.isEmpty()) {
                    return Map.of("processing_ms", 0, "violations", List.of());
                }
                recordAiSuccess(session.getSessionId());
                return response;
            } catch (HttpStatusCodeException ex) {
                lastError = ex;
                String body = ex.getResponseBodyAsString();

                boolean aiSessionMissing = ex.getStatusCode() == HttpStatus.NOT_FOUND
                        && body != null
                        && (body.contains("Session is not active")
                                || body.contains("Session not found")
                                || body.contains("SESSION_NOT_ACTIVE"));

                boolean transientError = ex.getStatusCode().is5xxServerError()
                        || ex.getStatusCode() == HttpStatus.TOO_MANY_REQUESTS
                        || aiSessionMissing;

                if (aiSessionMissing && !aiReseeded) {
                    reseedAiSession(session);
                    aiReseeded = true;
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

        recordAiFailure(session.getSessionId());
        String message = lastError == null ? "AI service unavailable" : lastError.getMessage();
        return Map.of(
                "processing_ms", 0,
                "violations", List.of(),
                "aiUnavailable", true,
                "aiErrorDetail", "AI service unavailable: " + message);
    }

    private Map<String, Object> callAiAudioService(ProctoringSession session, AnalyzeAudioRequest request) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", session.getSessionId());
        payload.put("audioData", request.getAudioBase64());
        payload.put("chunkId", request.getChunkId());
        payload.put("clientTimestamp", request.getClientTimestamp());
        if (request.getSampleRate() != null && request.getSampleRate() > 0) {
            payload.put("sampleRate", request.getSampleRate());
        }

        Exception lastError = null;
        boolean aiReseeded = false;

        for (int attempt = 1; attempt <= AI_ANALYZE_MAX_RETRIES; attempt++) {
            try {
                Map<String, Object> response = aiProctoringGateway.analyzeAudio(payload);
                if (response == null || response.isEmpty()) {
                    return Map.of("processing_ms", 0, "violations", List.of());
                }
                recordAiSuccess(session.getSessionId());
                return response;
            } catch (HttpStatusCodeException ex) {
                lastError = ex;
                String body = ex.getResponseBodyAsString();

                boolean aiSessionMissing = ex.getStatusCode() == HttpStatus.NOT_FOUND
                        && body != null
                        && (body.contains("Session is not active")
                                || body.contains("Session not found")
                                || body.contains("SESSION_NOT_ACTIVE"));

                boolean transientError = ex.getStatusCode().is5xxServerError()
                        || ex.getStatusCode() == HttpStatus.TOO_MANY_REQUESTS
                        || aiSessionMissing;

                if (aiSessionMissing && !aiReseeded) {
                    reseedAiSession(session);
                    aiReseeded = true;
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

        recordAiFailure(session.getSessionId());
        String message = lastError == null ? "AI service unavailable" : lastError.getMessage();
        return Map.of(
                "processing_ms", 0,
                "violations", List.of(),
                "aiUnavailable", true,
                "aiErrorDetail", "AI audio service unavailable: " + message);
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
        payload.put("eventType", "SESSION_WARNING");
        payload.put("warningType", "AI_SERVICE_UNAVAILABLE");
        payload.put("sessionId", sessionId);
        payload.put("message", "AI verification is reconnecting. Your exam continues normally.");
        payload.put("details", detail);
        payload.put("at", LocalDateTime.now().toString());

        messagingTemplate.convertAndSend(
                "/topic/proctoring/session/" + sessionId + "/status",
                payload);

        auditLogService.logEvent(
                session.getStudent().getEmail(),
                session.getStudent().getRole().name(),
                "AI_SERVICE",
                sessionId,
                "AI_UNAVAILABLE",
                null,
                Map.of("detail", detail),
                null,
                null,
                "AI outage fallback");
    }

    private String buildPolicySnapshotJson(Assessment assessment) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("aiProctoring", true);
        snapshot.put("tabSwitchDetectionEnabled", true);
        snapshot.put("multiTabDetectionEnabled", true);
        snapshot.put("tabSwitchLimit", DEFAULT_TAB_SWITCH_LIMIT);
        snapshot.put("copyPasteAllowed", false);
        snapshot.put("pasteInAnswersAllowed", false);
        snapshot.put("fullscreenRequired", true);
        snapshot.put("clipboardMonitoring", true);
        snapshot.put("rightClickDisabled", true);
        snapshot.put("keyboardBlockingEnabled", true);
        snapshot.put("textSelectionDisabled", true);
        snapshot.put("webcamMonitoring", true);
        snapshot.put("screenMonitoring", true);
        snapshot.put("faceDetectionEnabled", true);
        snapshot.put("multipleFaceDetection", true);
        snapshot.put("audioMonitoring", true);
        snapshot.put("warningThreshold", DEFAULT_WARNING_THRESHOLD);
        snapshot.put("autoTerminate", true);
        snapshot.put("maxViolationLimit", DEFAULT_MAX_VIOLATION_LIMIT);
        snapshot.put("heartbeatTimeoutSeconds", DEFAULT_HEARTBEAT_TIMEOUT_SECONDS);
        snapshot.put("disconnectAutoSubmit", true);
        snapshot.put("singleDeviceLogin", true);
        snapshot.put("questionRandomizationEnabled", true);
        snapshot.put("oneQuestionAtATimeMode", false);
        snapshot.put("noBackNavigationEnabled", false);
        snapshot.put("hiddenTestCasesEnabled", true);

        if (assessment != null && assessment.getProctoringPolicy() != null) {
            com.miniprojects.learnandassessportal.model.ProctoringPolicy policy = assessment.getProctoringPolicy();
            snapshot.put("aiProctoring", Boolean.TRUE.equals(policy.getAiProctoring()));
            snapshot.put("tabSwitchDetectionEnabled", Boolean.TRUE.equals(policy.getTabSwitchDetectionEnabled()));
            snapshot.put("multiTabDetectionEnabled", Boolean.TRUE.equals(policy.getMultiTabDetectionEnabled()));
            snapshot.put("tabSwitchLimit", Math.max(1,
                    policy.getTabSwitchLimit() == null ? DEFAULT_TAB_SWITCH_LIMIT : policy.getTabSwitchLimit()));
            snapshot.put("copyPasteAllowed", Boolean.TRUE.equals(policy.getCopyPasteAllowed()));
            snapshot.put("pasteInAnswersAllowed", Boolean.TRUE.equals(policy.getPasteInAnswersAllowed()));
            snapshot.put("fullscreenRequired", Boolean.TRUE.equals(policy.getFullscreenRequired()));
            snapshot.put("clipboardMonitoring", Boolean.TRUE.equals(policy.getClipboardMonitoring()));
            snapshot.put("rightClickDisabled", Boolean.TRUE.equals(policy.getRightClickDisabled()));
            snapshot.put("keyboardBlockingEnabled", Boolean.TRUE.equals(policy.getKeyboardBlockingEnabled()));
            snapshot.put("textSelectionDisabled", Boolean.TRUE.equals(policy.getTextSelectionDisabled()));
            snapshot.put("webcamMonitoring", Boolean.TRUE.equals(policy.getWebcamMonitoring()));
            snapshot.put("screenMonitoring", Boolean.TRUE.equals(policy.getScreenMonitoring()));
            snapshot.put("faceDetectionEnabled", Boolean.TRUE.equals(policy.getFaceDetectionEnabled()));
            snapshot.put("multipleFaceDetection", Boolean.TRUE.equals(policy.getMultipleFaceDetection()));
            snapshot.put("audioMonitoring", Boolean.TRUE.equals(policy.getAudioMonitoring()));
            snapshot.put("warningThreshold", Math.max(1,
                    policy.getWarningThreshold() == null ? DEFAULT_WARNING_THRESHOLD : policy.getWarningThreshold()));
            snapshot.put("autoTerminate", Boolean.TRUE.equals(policy.getAutoTerminate()));
            snapshot.put("maxViolationLimit",
                    Math.max(1, policy.getMaxViolationLimit() == null ? DEFAULT_MAX_VIOLATION_LIMIT
                            : policy.getMaxViolationLimit()));
            snapshot.put("heartbeatTimeoutSeconds",
                    Math.max(5, policy.getHeartbeatTimeoutSeconds() == null ? DEFAULT_HEARTBEAT_TIMEOUT_SECONDS
                            : policy.getHeartbeatTimeoutSeconds()));
            snapshot.put("disconnectAutoSubmit", Boolean.TRUE.equals(policy.getDisconnectAutoSubmit()));
            snapshot.put("singleDeviceLogin", Boolean.TRUE.equals(policy.getSingleDeviceLogin()));
            snapshot.put("questionRandomizationEnabled", Boolean.TRUE.equals(policy.getQuestionRandomizationEnabled()));
            snapshot.put("oneQuestionAtATimeMode", Boolean.TRUE.equals(policy.getOneQuestionAtATimeMode()));
            snapshot.put("noBackNavigationEnabled", Boolean.TRUE.equals(policy.getNoBackNavigationEnabled()));
            snapshot.put("hiddenTestCasesEnabled", Boolean.TRUE.equals(policy.getHiddenTestCasesEnabled()));
            // V007 fields
            snapshot.put("microphoneRequired", Boolean.TRUE.equals(policy.getMicrophoneRequired()));
            snapshot.put("faceVisibilityCheck", Boolean.TRUE.equals(policy.getFaceVisibilityCheck()));
            snapshot.put("identityVerification", Boolean.TRUE.equals(policy.getIdentityVerification()));
            snapshot.put("profilePhotoMatching", Boolean.TRUE.equals(policy.getProfilePhotoMatching()));
            snapshot.put("personDetection", Boolean.TRUE.equals(policy.getPersonDetection()));
            snapshot.put("mobilePhoneDetection", Boolean.TRUE.equals(policy.getMobilePhoneDetection()));
            snapshot.put("prohibitedObjectDetection", Boolean.TRUE.equals(policy.getProhibitedObjectDetection()));
            snapshot.put("lookingAwayDetection", Boolean.TRUE.equals(policy.getLookingAwayDetection()));
            snapshot.put("browserFocusDetection", Boolean.TRUE.equals(policy.getBrowserFocusDetection()));
            snapshot.put("screenshotOnViolation", Boolean.TRUE.equals(policy.getScreenshotOnViolation()));
            snapshot.put("realTimeMonitoring", Boolean.TRUE.equals(policy.getRealTimeMonitoring()));
            snapshot.put("liveNotifications", Boolean.TRUE.equals(policy.getLiveNotifications()));
            snapshot.put("optionalWebcamRequired", Boolean.TRUE.equals(policy.getOptionalWebcamRequired()));
            snapshot.put("optionalScreenSharingRequired", Boolean.TRUE.equals(policy.getOptionalScreenSharingRequired()));
            snapshot.put("webcamRequired", Boolean.TRUE.equals(policy.getWebcamRequired()));
            snapshot.put("screenSharingRequired", Boolean.TRUE.equals(policy.getScreenSharingRequired()));
            snapshot.put("continuousIdentityVerification", Boolean.TRUE.equals(policy.getContinuousIdentityVerification()));
            snapshot.put("captureEvidenceOnViolation", Boolean.TRUE.equals(policy.getCaptureEvidenceOnViolation()));
            snapshot.put("assessmentMonitoringEnabled", Boolean.TRUE.equals(policy.getAssessmentMonitoringEnabled()));
        }

        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (Exception ex) {
            return "{\"aiProctoring\":true,\"tabSwitchDetectionEnabled\":true,\"multiTabDetectionEnabled\":true,\"tabSwitchLimit\":2,\"copyPasteAllowed\":false,\"pasteInAnswersAllowed\":false,\"fullscreenRequired\":true,\"clipboardMonitoring\":true,\"rightClickDisabled\":true,\"keyboardBlockingEnabled\":true,\"textSelectionDisabled\":true,\"webcamMonitoring\":true,\"screenMonitoring\":true,\"faceDetectionEnabled\":true,\"multipleFaceDetection\":true,\"audioMonitoring\":true,\"warningThreshold\":3,\"autoTerminate\":true,\"maxViolationLimit\":5,\"heartbeatTimeoutSeconds\":45,\"disconnectAutoSubmit\":true,\"singleDeviceLogin\":true,\"questionRandomizationEnabled\":true,\"oneQuestionAtATimeMode\":false,\"noBackNavigationEnabled\":false,\"hiddenTestCasesEnabled\":true,\"microphoneRequired\":false,\"faceVisibilityCheck\":true,\"identityVerification\":true,\"profilePhotoMatching\":true,\"personDetection\":true,\"mobilePhoneDetection\":true,\"prohibitedObjectDetection\":true,\"lookingAwayDetection\":true,\"browserFocusDetection\":true,\"screenshotOnViolation\":true,\"realTimeMonitoring\":true,\"liveNotifications\":true,\"optionalWebcamRequired\":false,\"optionalScreenSharingRequired\":false,\"webcamRequired\":true,\"screenSharingRequired\":true,\"continuousIdentityVerification\":false,\"captureEvidenceOnViolation\":true,\"assessmentMonitoringEnabled\":true}";
        }
    }

    private Integer resolvePolicyVersion(Assessment assessment) {
        if (assessment != null && assessment.getProctoringPolicy() != null
                && assessment.getProctoringPolicy().getPolicyVersion() != null) {
            return assessment.getProctoringPolicy().getPolicyVersion();
        }
        return 1;
    }

    private Map<String, Object> resolveAssessmentPolicy(Assessment assessment) {
        try {
            return objectMapper.readValue(buildPolicySnapshotJson(assessment),
                    new TypeReference<Map<String, Object>>() {
                    });
        } catch (Exception ignored) {
            return new HashMap<>();
        }
    }

    private String safeTrim(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }

    private Map<String, Object> resolveSessionPolicy(ProctoringSession session) {
        if (session != null && session.getPolicySnapshotJson() != null && !session.getPolicySnapshotJson().isBlank()) {
            try {
                return objectMapper.readValue(session.getPolicySnapshotJson(),
                        new TypeReference<Map<String, Object>>() {
                        });
            } catch (Exception ignored) {
                // Fallback to defaults below.
            }
        }

        if (session != null && session.getAssessment() != null) {
            try {
                return objectMapper.readValue(buildPolicySnapshotJson(session.getAssessment()),
                        new TypeReference<Map<String, Object>>() {
                        });
            } catch (Exception ignored) {
                // Fallback to hard defaults below.
            }
        }

        Map<String, Object> fallback = new HashMap<>();
        fallback.put("aiProctoring", true);
        fallback.put("tabSwitchDetectionEnabled", true);
        fallback.put("tabSwitchLimit", DEFAULT_TAB_SWITCH_LIMIT);
        fallback.put("multiTabDetectionEnabled", true);
        fallback.put("copyPasteAllowed", false);
        fallback.put("pasteInAnswersAllowed", false);
        fallback.put("fullscreenRequired", true);
        fallback.put("clipboardMonitoring", true);
        fallback.put("rightClickDisabled", true);
        fallback.put("keyboardBlockingEnabled", true);
        fallback.put("textSelectionDisabled", true);
        fallback.put("faceDetectionEnabled", true);
        fallback.put("multipleFaceDetection", true);
        fallback.put("audioMonitoring", true);
        fallback.put("warningThreshold", DEFAULT_WARNING_THRESHOLD);
        fallback.put("autoTerminate", true);
        fallback.put("maxViolationLimit", DEFAULT_MAX_VIOLATION_LIMIT);
        fallback.put("heartbeatTimeoutSeconds", DEFAULT_HEARTBEAT_TIMEOUT_SECONDS);
        fallback.put("disconnectAutoSubmit", true);
        fallback.put("singleDeviceLogin", true);
        fallback.put("questionRandomizationEnabled", true);
        fallback.put("oneQuestionAtATimeMode", false);
        fallback.put("noBackNavigationEnabled", false);
        fallback.put("hiddenTestCasesEnabled", true);
        fallback.put("microphoneRequired", false);
        fallback.put("faceVisibilityCheck", true);
        fallback.put("identityVerification", true);
        fallback.put("profilePhotoMatching", true);
        fallback.put("personDetection", true);
        fallback.put("mobilePhoneDetection", true);
        fallback.put("prohibitedObjectDetection", true);
        fallback.put("lookingAwayDetection", true);
        fallback.put("browserFocusDetection", true);
        fallback.put("screenshotOnViolation", true);
        fallback.put("realTimeMonitoring", true);
        fallback.put("liveNotifications", true);
        fallback.put("optionalWebcamRequired", false);
        fallback.put("optionalScreenSharingRequired", false);
        fallback.put("webcamRequired", true);
        fallback.put("screenSharingRequired", true);
        fallback.put("continuousIdentityVerification", true);
        fallback.put("captureEvidenceOnViolation", true);
        fallback.put("assessmentMonitoringEnabled", true);
        return fallback;
    }

    private boolean policyFlag(Map<String, Object> policy, String key, boolean defaultValue) {
        Object value = policy.get(key);
        if (value instanceof Boolean b)
            return b;
        if (value instanceof String s)
            return Boolean.parseBoolean(s);
        return defaultValue;
    }

    private int policyInt(Map<String, Object> policy, String key, int defaultValue) {
        Object value = policy.get(key);
        if (value instanceof Number n)
            return Math.max(1, n.intValue());
        if (value instanceof String s) {
            try {
                return Math.max(1, Integer.parseInt(s));
            } catch (Exception ignored) {
                return defaultValue;
            }
        }
        return defaultValue;
    }

    /**
     * Snapshots the latest cached webcam + screen frames for a session when the
     * proctoring policy enables evidence capture, returning a JSON document like
     * {@code {"webcam": "data:image/...", "screen": "data:image/..."}}. Returns
     * {@code null} when capture is disabled or no frames are cached.
     */
    private String captureViolationScreenshot(ProctoringSession session) {
        try {
            if (session == null || session.getSessionId() == null) {
                return null;
            }
            Map<String, Object> policy = resolveSessionPolicy(session);
            if (!policyFlag(policy, "screenshotOnViolation", true)
                    || !policyFlag(policy, "captureEvidenceOnViolation", true)) {
                return null;
            }
            String webcam = frameCacheService.getWebcamFrame(session.getSessionId());
            String screen = frameCacheService.getScreenFrame(session.getSessionId());
            if (webcam == null && screen == null) {
                return null;
            }
            Map<String, String> evidence = new HashMap<>();
            if (webcam != null) {
                evidence.put("webcam", toDataUri(webcam));
            }
            if (screen != null) {
                evidence.put("screen", toDataUri(screen));
            }
            return objectMapper.writeValueAsString(evidence);
        } catch (Exception ex) {
            log.warn("Failed to capture violation screenshot for session {}: {}", session == null ? "null"
                    : session.getSessionId(), ex.getMessage());
            return null;
        }
    }

    /**
     * Ensures an evidence frame is rendered as a data URI. The webcam/screen
     * capture pipeline strips the MIME prefix (raw base64 from a canvas
     * toDataURL split), so it is re-added here so the stored JSON can be fed
     * straight into an <img> src by the report UI.
     */
    private String toDataUri(String frame) {
        if (frame == null || frame.startsWith("data:")) {
            return frame;
        }
        return "data:image/jpeg;base64," + frame;
    }

    private boolean shouldTrackViolation(ProctoringSession session, String violationType) {
        String normalized = normalizePolicyReason(violationType);
        if (normalized == null)
            return true;

        // These are control-only browser restrictions and should not be treated as
        // violations.
        if (isControlOnlyClientEvent(normalized)) {
            return false;
        }

        Map<String, Object> policy = resolveSessionPolicy(session);

        boolean aiProctoring = policyFlag(policy, "aiProctoring", true);
        boolean tabDetection = policyFlag(policy, "tabSwitchDetectionEnabled", true);
        boolean multiTabDetection = policyFlag(policy, "multiTabDetectionEnabled", true);
        boolean copyPasteAllowed = policyFlag(policy, "copyPasteAllowed", false);
        boolean pasteInAnswersAllowed = policyFlag(policy, "pasteInAnswersAllowed", false);
        boolean clipboardMonitoring = policyFlag(policy, "clipboardMonitoring", true);
        boolean rightClickDisabled = policyFlag(policy, "rightClickDisabled", true);
        boolean keyboardBlockingEnabled = policyFlag(policy, "keyboardBlockingEnabled", true);
        boolean fullscreenRequired = policyFlag(policy, "fullscreenRequired", true);
        boolean faceDetectionEnabled = policyFlag(policy, "faceDetectionEnabled", true);
        boolean multipleFaceDetection = policyFlag(policy, "multipleFaceDetection", true);
        boolean audioMonitoring = policyFlag(policy, "audioMonitoring", true);

        // V007 fields
        boolean faceVisibilityCheck = policyFlag(policy, "faceVisibilityCheck", true);
        boolean personDetection = policyFlag(policy, "personDetection", true);
        boolean mobilePhoneDetection = policyFlag(policy, "mobilePhoneDetection", true);
        boolean prohibitedObjectDetection = policyFlag(policy, "prohibitedObjectDetection", true);
        boolean lookingAwayDetectionFlag = policyFlag(policy, "lookingAwayDetection", true);
        boolean browserFocusDetection = policyFlag(policy, "browserFocusDetection", true);
        boolean captureEvidenceOnViolation = policyFlag(policy, "captureEvidenceOnViolation", true);

        if ((normalized.contains("TAB") || normalized.contains("WINDOW_BLUR")) && !tabDetection) {
            return false;
        }
        if (normalized.contains("MULTI_TAB") && !multiTabDetection) {
            return false;
        }
        if (normalized.contains("FULLSCREEN") && !fullscreenRequired) {
            return false;
        }
        if ((normalized.contains("COPY") || normalized.contains("PASTE") || normalized.contains("CLIPBOARD"))
                && copyPasteAllowed) {
            return false;
        }
        if (normalized.contains("PASTE") && pasteInAnswersAllowed) {
            return false;
        }
        if ((normalized.contains("COPY") || normalized.contains("PASTE") || normalized.contains("CLIPBOARD"))
                && !clipboardMonitoring) {
            return false;
        }
        if ((normalized.contains("RIGHT_CLICK") || normalized.contains("CONTEXTMENU")) && !rightClickDisabled) {
            return false;
        }
        if (normalized.contains("KEYBOARD") && !keyboardBlockingEnabled) {
            return false;
        }
        if ((normalized.contains("NO_FACE") || normalized.contains("NO_PERSON")
                || normalized.contains("FACE_NOT_VISIBLE")) && !faceDetectionEnabled) {
            return false;
        }
        if (normalized.contains("MULTIPLE_FACE") && !multipleFaceDetection) {
            return false;
        }
        if ((normalized.contains("VOICE") || normalized.contains("NOISE") || normalized.contains("SPEAKER")
                || normalized.contains("AUDIO")) && !audioMonitoring) {
            return false;
        }

        // V007 specific detection toggles
        if (normalized.contains("FACE_NOT_VISIBLE") && !faceVisibilityCheck) return false;
        if (normalized.contains("NO_PERSON") && !personDetection) return false;
        if ((normalized.contains("PHONE") || normalized.contains("MOBILE")) && !mobilePhoneDetection) return false;
        if ((normalized.contains("BOOK") || normalized.contains("OBJECT")
                || normalized.contains("UNAUTHORIZED") || normalized.contains("MATERIAL")) && !prohibitedObjectDetection) return false;
        if (normalized.contains("LOOKING_AWAY") && !lookingAwayDetectionFlag) return false;
        if ((normalized.contains("WINDOW_BLUR") || normalized.contains("BROWSER_FOCUS")) && !browserFocusDetection) return false;
        if (normalized.contains("EVIDENCE") && !captureEvidenceOnViolation) return false;

        boolean aiOnlyViolation = normalized.contains("PHONE")
                || normalized.contains("MOBILE")
                || normalized.contains("BOOK")
                || normalized.contains("OBJECT")
                || normalized.contains("UNAUTHORIZED")
                || normalized.contains("FACE")
                || normalized.contains("LOOKING")
                || normalized.contains("SUSPICIOUS");

        if (aiOnlyViolation && !aiProctoring) {
            return false;
        }

        return true;
    }

    private boolean isControlOnlyClientEvent(String normalizedType) {
        return normalizedType.contains("CLIPBOARD")
                || normalizedType.contains("COPY")
                || normalizedType.contains("PASTE")
                || normalizedType.contains("CONTEXTMENU")
                || normalizedType.contains("RIGHT_CLICK")
                || normalizedType.contains("KEYBOARD")
                || normalizedType.contains("TEXT_SELECTION");
    }

    private boolean isAiMonitoringEnabled(ProctoringSession session) {
        Map<String, Object> policy = resolveSessionPolicy(session);
        return policyFlag(policy, "aiProctoring", true);
    }

    /**
     * Releases the AI capacity lease + the engine's in-memory session for a
     * terminal proctoring session. Called on EVERY terminal path so the 20-slot
     * budget is freed immediately (the reconcile sweep is the safety net). The
     * engine stop is best-effort: a failure here must never break finish/terminate.
     */
    private void releaseAiSession(ProctoringSession session) {
        if (session == null || session.getSessionId() == null || session.getSessionId().isBlank()) {
            return;
        }
        if (!isAiMonitoringEnabled(session)) {
            return;
        }
        try {
            aiProctoringGateway.stopProctoringSession(session.getSessionId());
        } catch (Exception ex) {
            log.warn("AI stop_proctoring failed for {}: {}", session.getSessionId(), ex.getMessage());
        }
        try {
            aiCapacityService.releaseSession(session.getSessionId());
        } catch (Exception ex) {
            log.warn("AI capacity lease release failed for {}: {}", session.getSessionId(), ex.getMessage());
        }
    }

    private boolean isAudioMonitoringEnabled(ProctoringSession session) {
        Map<String, Object> policy = resolveSessionPolicy(session);
        return policyFlag(policy, "audioMonitoring", true);
    }

    private Map<String, Object> buildMonitoringPolicyPayload(ProctoringSession session) {
        Map<String, Object> policy = resolveSessionPolicy(session);
        Map<String, Object> payload = new HashMap<>();
        payload.put("aiProctoring", policyFlag(policy, "aiProctoring", true));
        payload.put("audioMonitoring", policyFlag(policy, "audioMonitoring", true));
        payload.put("faceDetectionEnabled", policyFlag(policy, "faceDetectionEnabled", true));
        payload.put("multipleFaceDetection", policyFlag(policy, "multipleFaceDetection", true));
        payload.put("clipboardMonitoring", policyFlag(policy, "clipboardMonitoring", true));
        payload.put("tabSwitchDetectionEnabled", policyFlag(policy, "tabSwitchDetectionEnabled", true));
        payload.put("multiTabDetectionEnabled", policyFlag(policy, "multiTabDetectionEnabled", true));
        payload.put("copyPasteAllowed", policyFlag(policy, "copyPasteAllowed", false));
        payload.put("pasteInAnswersAllowed", policyFlag(policy, "pasteInAnswersAllowed", false));
        payload.put("fullscreenRequired", policyFlag(policy, "fullscreenRequired", true));
        payload.put("rightClickDisabled", policyFlag(policy, "rightClickDisabled", true));
        payload.put("keyboardBlockingEnabled", policyFlag(policy, "keyboardBlockingEnabled", true));
        payload.put("textSelectionDisabled", policyFlag(policy, "textSelectionDisabled", true));
        payload.put("singleDeviceLogin", policyFlag(policy, "singleDeviceLogin", true));
        payload.put("heartbeatTimeoutSeconds",
                policyInt(policy, "heartbeatTimeoutSeconds", DEFAULT_HEARTBEAT_TIMEOUT_SECONDS));
        payload.put("disconnectAutoSubmit", policyFlag(policy, "disconnectAutoSubmit", true));
        payload.put("questionRandomizationEnabled", policyFlag(policy, "questionRandomizationEnabled", true));
        payload.put("oneQuestionAtATimeMode", policyFlag(policy, "oneQuestionAtATimeMode", false));
        payload.put("noBackNavigationEnabled", policyFlag(policy, "noBackNavigationEnabled", false));
        payload.put("hiddenTestCasesEnabled", policyFlag(policy, "hiddenTestCasesEnabled", true));
        payload.put("policyVersion", policyInt(policy, "policyVersion",
                session.getPolicyVersion() == null ? 1 : session.getPolicyVersion()));
        // V007 fields
        payload.put("microphoneRequired", policyFlag(policy, "microphoneRequired", false));
        payload.put("faceVisibilityCheck", policyFlag(policy, "faceVisibilityCheck", true));
        payload.put("identityVerification", policyFlag(policy, "identityVerification", true));
        payload.put("profilePhotoMatching", policyFlag(policy, "profilePhotoMatching", true));
        payload.put("personDetection", policyFlag(policy, "personDetection", true));
        payload.put("mobilePhoneDetection", policyFlag(policy, "mobilePhoneDetection", true));
        payload.put("prohibitedObjectDetection", policyFlag(policy, "prohibitedObjectDetection", true));
        payload.put("lookingAwayDetection", policyFlag(policy, "lookingAwayDetection", true));
        payload.put("browserFocusDetection", policyFlag(policy, "browserFocusDetection", true));
        payload.put("screenshotOnViolation", policyFlag(policy, "screenshotOnViolation", true));
        payload.put("realTimeMonitoring", policyFlag(policy, "realTimeMonitoring", true));
        payload.put("liveNotifications", policyFlag(policy, "liveNotifications", true));
        payload.put("optionalWebcamRequired", policyFlag(policy, "optionalWebcamRequired", false));
        payload.put("optionalScreenSharingRequired", policyFlag(policy, "optionalScreenSharingRequired", false));
        payload.put("webcamRequired", policyFlag(policy, "webcamRequired", true));
        payload.put("screenSharingRequired", policyFlag(policy, "screenSharingRequired", true));
        payload.put("continuousIdentityVerification", policyFlag(policy, "continuousIdentityVerification", true));
        payload.put("captureEvidenceOnViolation", policyFlag(policy, "captureEvidenceOnViolation", true));
        payload.put("assessmentMonitoringEnabled", policyFlag(policy, "assessmentMonitoringEnabled", true));
        return payload;
    }

    private void publishRiskScoreUpdate(ProctoringSession session, String violationType, String severity,
            double delta) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("event", "RISK");
        payload.put("eventType", "RISK_SCORE_UPDATE");
        payload.put("sessionId", session.getSessionId());
        payload.put("assessmentId", session.getAssessment().getAssessmentId());
        payload.put("violationType", violationType);
        payload.put("severity", severity);
        payload.put("riskDelta", delta);
        payload.put("riskScore", session.getRiskScore());
        payload.put("totalWarnings", session.getTotalWarnings());
        payload.put("totalViolations", session.getTotalViolations());
        payload.put("timestamp", LocalDateTime.now().toString());

        messagingTemplate.convertAndSend(
                "/topic/proctoring/session/" + session.getSessionId() + "/status",
                payload);
    }

    private void enforcePolicyThresholds(ProctoringSession session, String violationType, String severity) {
        Map<String, Object> policy = resolveSessionPolicy(session);
        int warningThreshold = policyInt(policy, "warningThreshold", DEFAULT_WARNING_THRESHOLD);
        int tabSwitchLimit = policyInt(policy, "tabSwitchLimit", DEFAULT_TAB_SWITCH_LIMIT);
        int maxViolationLimit = policyInt(policy, "maxViolationLimit", DEFAULT_MAX_VIOLATION_LIMIT);
        boolean autoTerminate = policyFlag(policy, "autoTerminate", true);

        if ((session.getTotalWarnings() == null ? 0 : session.getTotalWarnings()) >= warningThreshold
                && !Boolean.TRUE.equals(warningThresholdNotified.get(session.getSessionId()))) {
            warningThresholdNotified.put(session.getSessionId(), true);
            Map<String, Object> warningPayload = new HashMap<>();
            warningPayload.put("event", "WARNING");
            warningPayload.put("eventType", "SESSION_WARNING");
            warningPayload.put("sessionId", session.getSessionId());
            warningPayload.put("message", "Warning threshold reached");
            warningPayload.put("warningThreshold", warningThreshold);
            warningPayload.put("totalWarnings", session.getTotalWarnings());
            warningPayload.put("timestamp", LocalDateTime.now().toString());
            messagingTemplate.convertAndSend(
                    "/topic/proctoring/session/" + session.getSessionId() + "/status",
                    warningPayload);
        }

        if (!autoTerminate || !ACTIVE_ENFORCEABLE_STATUSES.contains(session.getStatus())) {
            return;
        }

        if ((session.getTabSwitchCount() == null ? 0 : session.getTabSwitchCount()) >= tabSwitchLimit) {
            terminateSessionWithReason(session, "TAB_SWITCH_LIMIT_REACHED", "TERMINATED_POLICY_TAB_LIMIT");
            return;
        }

        if ((session.getTotalViolations() == null ? 0 : session.getTotalViolations()) >= maxViolationLimit) {
            terminateSessionWithReason(session, "POLICY_MAX_VIOLATIONS_REACHED", "TERMINATED_POLICY_MAX_VIOLATIONS");
            return;
        }

        if ((session.getRiskScore() == null ? 0.0 : session.getRiskScore()) >= RISK_TERMINATION_THRESHOLD) {
            terminateSessionWithReason(session, "RISK_THRESHOLD_REACHED", "TERMINATED_POLICY_RISK_THRESHOLD");
            return;
        }

        if (violationType != null && violationType.toUpperCase(Locale.ROOT).contains("INACTIVITY")
                && (session.getTotalWarnings() == null ? 0 : session.getTotalWarnings()) >= warningThreshold) {
            terminateSessionWithReason(session, "INACTIVITY_TIMEOUT", "TERMINATED_POLICY_WARNING_THRESHOLD");
        }
    }

    private Double toDouble(Object value) {
        if (value == null)
            return null;
        if (value instanceof Number n)
            return n.doubleValue();
        try {
            return Double.parseDouble(value.toString());
        } catch (Exception ex) {
            return null;
        }
    }

    private Long toLong(Object value) {
        if (value == null)
            return 0L;
        if (value instanceof Number n)
            return n.longValue();
        try {
            return Long.parseLong(value.toString());
        } catch (Exception ex) {
            return 0L;
        }
    }

    private Boolean boolOrNull(Object value) {
        if (value == null)
            return null;
        if (value instanceof Boolean b)
            return b;
        return Boolean.parseBoolean(value.toString());
    }

    private double validateConfidenceThreshold(double threshold) {
        if (threshold < 0.0 || threshold > 1.0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "confidenceThreshold must be between 0.0 and 1.0");
        }
        return threshold;
    }

    private void validateAiResponseIntegrity(String sessionId, Map<String, Object> aiResponse) {
        if (!requireSignedAiResponses) {
            return;
        }
        if (aiResponseSigningKey == null || aiResponseSigningKey.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI response signing key not configured");
        }
        if (aiResponse == null || aiResponse.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI response missing");
        }
        Object modelVersionObj = aiResponse.get("modelVersion");
        Object timestampObj = aiResponse.get("timestamp");
        Object signatureObj = aiResponse.get("signature");
        if (modelVersionObj == null || timestampObj == null || signatureObj == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI response signature missing");
        }
        String modelVersion = String.valueOf(modelVersionObj);
        String signature = String.valueOf(signatureObj);
        long timestamp;
        try {
            timestamp = Long.parseLong(String.valueOf(timestampObj));
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI response timestamp is not a valid number");
        }

        if (aiModelVersion != null && !aiModelVersion.isBlank() && !aiModelVersion.equals(modelVersion)) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI model version mismatch");
        }

        long now = System.currentTimeMillis() / 1000;
        if (Math.abs(now - timestamp) > 120) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI response timestamp expired");
        }

        String violationsJson = "[]";
        try {
            Object violations = aiResponse.getOrDefault("violations", List.of());
            violationsJson = objectMapper.writeValueAsString(violations);
        } catch (Exception ignored) {
            // Leave default.
        }

        String payload = sessionId + "." + timestamp + "." + modelVersion + "." + violationsJson;
        String expected = hmacSha256(payload, aiResponseSigningKey);
        if (!constantTimeEquals(expected, signature)) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI response signature invalid");
        }
    }

    private String hmacSha256(String data, String key) {
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI signature validation failed");
        }
    }

    private boolean constantTimeEquals(String expected, String actual) {
        if (expected == null || actual == null) {
            return false;
        }
        byte[] a = expected.getBytes(StandardCharsets.UTF_8);
        byte[] b = actual.getBytes(StandardCharsets.UTF_8);
        if (a.length != b.length) {
            return false;
        }
        int result = 0;
        for (int i = 0; i < a.length; i++) {
            result |= a[i] ^ b[i];
        }
        return result == 0;
    }

    private void startAiSession(ProctoringSession session) {
        startAiSession(session, null);
    }

    private void startAiSession(ProctoringSession session, String referenceEmbedding) {
        Exception lastError = null;
        for (int attempt = 1; attempt <= AI_ANALYZE_MAX_RETRIES; attempt++) {
            try {
                if (referenceEmbedding != null && !referenceEmbedding.isBlank()) {
                    aiProctoringGateway.startProctoringSessionWithFace(
                            session.getSessionId(),
                            session.getStudent().getUserId(),
                            session.getAssessment().getAssessmentId(),
                            referenceEmbedding);
                } else {
                    aiProctoringGateway.startProctoringSession(
                            session.getSessionId(),
                            session.getStudent().getUserId(),
                            session.getAssessment().getAssessmentId());
                }
                return;
            } catch (Exception ex) {
                lastError = ex;
                log.warn("AI session start attempt {}/{} failed for session {}: {}",
                        attempt, AI_ANALYZE_MAX_RETRIES, session.getSessionId(), ex.getMessage());
                if (attempt < AI_ANALYZE_MAX_RETRIES) {
                    try {
                        Thread.sleep(AI_RETRY_BACKOFF_MS * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
        if (lastError != null) {
            log.error("AI session start failed after {} retries for session {}: {}",
                    AI_ANALYZE_MAX_RETRIES, session.getSessionId(), lastError.getMessage());
        }
    }

    private void reseedAiSession(ProctoringSession session) {
        try {
            startAiSession(session);
        } catch (Exception ex) {
            log.warn("AI session re-seed failed for {}: {}", session.getSessionId(), ex.getMessage());
            return;
        }
        // The AI engine stores the reference face embedding in memory, so an engine
        // restart / session loss silently disables continuous identity verification.
        // Re-register the captured face frame so verification resumes after re-seed.
        String frame = session.getReferenceEmbedding();
        if (frame != null && !frame.isBlank()) {
            try {
                registerFaceInAi(session.getSessionId(), frame, loadProfilePhotoBase64(session.getStudent()));
            } catch (Exception ex) {
                log.warn("AI face re-registration after re-seed failed for {}: {}", session.getSessionId(), ex.getMessage());
            }
        }
    }

    private Map<String, Object> registerFaceInAi(String sessionId, String frameBase64, String referenceImageData) {
        for (int attempt = 1; attempt <= AI_ANALYZE_MAX_RETRIES; attempt++) {
            try {
                Map<String, Object> result = referenceImageData != null && !referenceImageData.isBlank()
                        ? aiProctoringGateway.registerFace(sessionId, frameBase64, referenceImageData)
                        : aiProctoringGateway.registerFace(sessionId, frameBase64);

                String errorCode = null;
                if (result.containsKey("errorCode")) {
                    errorCode = String.valueOf(result.get("errorCode"));
                } else if (result.containsKey("error")) {
                    errorCode = String.valueOf(result.get("error"));
                }

                if (errorCode != null) {
                    log.warn("AI face registration returned {} for session {}: {}",
                            errorCode, sessionId, result.get("message"));
                    Map<String, Object> response = new HashMap<>();
                    response.put("identityVerified", false);
                    response.put("faceConfidence", null);
                    response.put("confidenceThreshold", identityConfidenceThreshold);
                    response.put("errorCode", errorCode);
                    response.put("message", result.getOrDefault("message",
                            "Face could not be detected. Please ensure you are in a well-lit area and looking directly at the camera."));
                    response.put("details", result.get("details"));
                    return response;
                }

                return result;
            } catch (Exception ex) {
                log.warn("AI face registration attempt {}/{} failed for session {}: {}",
                        attempt, AI_ANALYZE_MAX_RETRIES, sessionId, ex.getMessage());
                if (attempt < AI_ANALYZE_MAX_RETRIES) {
                    try {
                        Thread.sleep(AI_RETRY_BACKOFF_MS * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
        Map<String, Object> fallback = new HashMap<>();
        fallback.put("identityVerified", false);
        fallback.put("faceConfidence", null);
        fallback.put("confidenceThreshold", identityConfidenceThreshold);
        fallback.put("errorCode", "AI_SERVICE_UNAVAILABLE");
        fallback.put("message", "AI identity service is currently unavailable. Please ensure the AI service is running and try again.");
        log.warn("AI face registration failed after {} retries for session {}", AI_ANALYZE_MAX_RETRIES, sessionId);
        return fallback;
    }

    private String loadProfilePhotoBase64(User student) {
        if (student == null || student.getAvatarUrl() == null || student.getAvatarUrl().isBlank()) {
            return null;
        }
        try {
            String avatarUrl = student.getAvatarUrl();
            String filename = avatarUrl.substring(avatarUrl.lastIndexOf("/") + 1);
            Path filePath = Paths.get(fileStorageDir, "avatars", filename);
            if (!Files.exists(filePath)) {
                log.warn("Profile photo not found on disk for user {}: {}", student.getUserId(), filePath);
                return null;
            }
            byte[] bytes = Files.readAllBytes(filePath);
            return Base64.getEncoder().encodeToString(bytes);
        } catch (Exception ex) {
            log.warn("Failed to load profile photo for user {}: {}", student.getUserId(), ex.getMessage());
            return null;
        }
    }

    private ProctoringSession validateSessionOwnership(String sessionId, String studentEmail) {
        User student = findStudentByEmail(studentEmail);
        ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        if (session.getStudent() == null || !Objects.equals(session.getStudent().getUserId(), student.getUserId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed to access this session");
        }
        return session;
    }

    private ProctoringSession findOwnedSessionForStudent(String sessionId, String studentEmail) {
        return validateSessionOwnership(sessionId, studentEmail);
    }

    private String extractViolationType(Map<String, Object> item) {
        Object violationTypeObj = item.get("violationType");
        if (violationTypeObj != null) {
            String explicit = String.valueOf(violationTypeObj).trim();
            if (!explicit.isBlank() && !"null".equalsIgnoreCase(explicit)) {
                return explicit;
            }
        }

        Object legacyViolationObj = item.get("violation");
        if (legacyViolationObj != null) {
            String legacy = String.valueOf(legacyViolationObj).trim();
            if (!legacy.isBlank() && !"null".equalsIgnoreCase(legacy)) {
                return legacy;
            }
        }

        return "UNKNOWN";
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
        if (session.getSessionTokenExpiresAt() != null
                && session.getSessionTokenExpiresAt().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Session token expired");
        }
        String expectedHash = session.getSessionTokenHash();
        if (expectedHash == null || !expectedHash.equals(hashToken(sessionToken))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid session token");
        }
    }

    @Transactional
    public void reportConcurrentLoginAttempt(Integer studentId, String ipAddress, String userAgent) {
        if (studentId == null)
            return;

        List<ProctoringSession.SessionStatus> activeStatuses = List.of(
                ProctoringSession.SessionStatus.APPROVED,
                ProctoringSession.SessionStatus.IN_PROGRESS,
                ProctoringSession.SessionStatus.RECONNECTED);

        List<ProctoringSession> activeSessions = sessionRepository
                .findByStudent_UserIdAndStatusInOrderByStartedAtDesc(studentId, activeStatuses);

        if (activeSessions.isEmpty())
            return;

        for (ProctoringSession session : activeSessions) {
            String details = String.format(
                    "Concurrent login attempt detected during proctored exam. ip=%s, userAgent=%s",
                    ipAddress == null ? "unknown" : ipAddress,
                    userAgent == null ? "unknown" : userAgent);

            ProctoringViolation violation = ProctoringViolation.builder()
                    .session(session)
                    .violationType(ViolationTypes.CONCURRENT_LOGIN_ATTEMPT)
                    .severity(ViolationSeverity.HIGH.name())
                    .confidence(1.0)
                    .details(details)
                    .screenshotData(captureViolationScreenshot(session))
                    .build();

            violation = violationRepository.save(violation);

            session.setTotalViolations(session.getTotalViolations() + 1);
            applyRiskAndCounters(session, violation.getViolationType(), violation.getSeverity());
            sessionRepository.save(session);

            ProctoringViolationDto dto = toDto(violation);

            Map<String, Object> alertPayload = new HashMap<>();
            alertPayload.put("event", "ALERT");
            alertPayload.put("eventType", "VIOLATION_ALERT");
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
                    alertPayload);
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

        if (type.contains("TAB")) {
            session.setTabSwitchCount((session.getTabSwitchCount() == null ? 0 : session.getTabSwitchCount()) + 1);
        }

        double currentRisk = session.getRiskScore() == null ? 0.0 : session.getRiskScore();
        double delta = calculateRiskDelta(type, level, warning);
        session.setRiskScore(Math.min(100.0, currentRisk + delta));

        publishRiskScoreUpdate(session, type, level, delta);
        enforcePolicyThresholds(session, type, level);
    }

    private boolean isWarningEvent(String violationType, String severity) {
        if (violationType != null && violationType.startsWith("WARNING_")) {
            return true;
        }
        return "LOW".equalsIgnoreCase(severity);
    }

    private double calculateRiskDelta(String violationType, String severity, boolean warning) {
        String type = violationType == null ? "UNKNOWN" : violationType.trim().toUpperCase(Locale.ROOT);

        if (warning) {
            if (type.contains("WINDOW_BLUR")) {
                return 8.0;
            }
            if (type.contains("FULLSCREEN")) {
                return 10.0;
            }
            if (type.contains("DEVTOOLS")) {
                return 10.0;
            }
            return 2.0;
        }

        if (type.contains("MULTI_TAB")) {
            return 28.0;
        }
        if (type.contains("TAB")) {
            return 14.0;
        }
        if (type.contains("DEVTOOLS")) {
            return 24.0;
        }
        if (type.contains("DRAG") || type.contains("DROP")) {
            return 22.0;
        }
        if (type.contains("RECORDING")) {
            return 20.0;
        }
        if (type.contains("UNLOAD")) {
            return 12.0;
        }
        if (type.contains("FULLSCREEN")) {
            return 10.0;
        }

        if ("CRITICAL".equals(severity)) {
            return 30.0;
        }
        if ("HIGH".equals(severity)) {
            return 18.0;
        }
        if (type.contains("MULTIPLE") || type.contains("PHONE")) {
            return 14.0;
        }
        if (type.contains("BOOK") || type.contains("DEVICE") || type.contains("OBJECT")) {
            return 12.0;
        }
        if (type.contains("SUSPICIOUS_BEHAVIOR")) {
            return 16.0;
        }
        if (type.contains("SPEAKER") || type.contains("VOICE") || type.contains("NOISE")) {
            return 10.0;
        }
        return 8.0;
    }
}
