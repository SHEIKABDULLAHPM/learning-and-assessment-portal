package com.miniprojects.learnandassessportal.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.miniprojects.learnandassessportal.service.ai.AiProctoringGateway;

import java.time.LocalDateTime;
import java.util.List;

/**
 * DB-backed admission control for the AI proctoring engine's capacity.
 *
 * The AI engine holds an in-memory session store bounded by MAX_SESSIONS (20) and
 * otherwise returns 503 SESSION_CAPACITY_REACHED. Until V034 the backend never
 * released engine sessions on terminal paths, so engine capacity could leak until
 * TTL eviction — with only 20 slots that is a hard guarantee to provide.
 *
 * This service treats the {@code ai_capacity_leases} table as the authoritative
 * admission record. A lease is acquired atomically just before the engine session
 * is started (registerFace), one row per student (UNIQUE student_id) per session
 * (UNIQUE session_id). Every terminal path releases it; a periodic sweep reaps
 * stale leases so an abandoned/expired lease can never permanently consume a slot.
 *
 * Admission rule: the INSERT ... SELECT ... WHERE (count &lt; limit) is atomic under
 * InnoDB, so concurrent acquirers can never overshoot the limit. The unique keys
 * additionally make re-acquisition idempotent (same session) and double-start
 * impossible (same student).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AiCapacityService {

    private final JdbcTemplate jdbcTemplate;
    private final AiProctoringGateway aiProctoringGateway;

    @Value("${proctoring.ai-capacity-limit:20}")
    private int aiCapacityLimit;

    @Value("${proctoring.ai-capacity-idle-timeout-minutes:20}")
    private long idleTimeoutMinutes;

    private static final String ACTIVE_SESSION_STATUSES =
            "'APPROVED','IN_PROGRESS','RECONNECTED'";

    /**
     * Acquires (or refreshes, for an idempotent resume) the AI capacity lease for
     * the student's proctoring session.
     *
     * @return true when the student is admitted; false when the capacity budget is
     *         exhausted or the student already holds a lease on another session.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean acquireLease(Long studentId, String sessionId, Long assessmentId) {
        if (sessionId == null || sessionId.isBlank()) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expiresAt = now.plusMinutes(idleTimeoutMinutes);

        // Idempotent resume: the same session already holds a lease (re-register,
        // engine restart re-seed, reconnect). Refresh the expiry and admit.
        Integer existing = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ai_capacity_leases WHERE session_id = ?",
                Integer.class, sessionId);
        if (existing != null && existing > 0) {
            jdbcTemplate.update(
                    "UPDATE ai_capacity_leases SET last_activity_at = ?, expires_at = ? WHERE session_id = ?",
                    now, expiresAt, sessionId);
            return true;
        }

        try {
            int inserted = jdbcTemplate.update(
                    "INSERT INTO ai_capacity_leases (student_id, session_id, assessment_id, last_activity_at, expires_at) " +
                            "SELECT ?, ?, ?, ?, ? WHERE (SELECT COUNT(*) FROM ai_capacity_leases) < ?",
                    studentId, sessionId, assessmentId, now, expiresAt, aiCapacityLimit);
            return inserted == 1;
        } catch (DuplicateKeyException ex) {
            // Lost a race on UNIQUE(student_id) / UNIQUE(session_id): either another
            // request just acquired for this session (fine) or the student already
            // holds a lease on a different session (must not hold two slots).
            Integer forThisSession = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM ai_capacity_leases WHERE session_id = ?",
                    Integer.class, sessionId);
            if (forThisSession != null && forThisSession > 0) {
                return true;
            }
            log.warn("AI capacity lease denied for student {} (session {}): student already holds a lease",
                    studentId, sessionId);
            return false;
        }
    }

    /**
     * Refreshes an existing lease's last-activity timestamp. Called on heartbeat so
     * live exams never look idle to the reconcile sweep.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void touchLease(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        try {
            jdbcTemplate.update(
                    "UPDATE ai_capacity_leases SET last_activity_at = ?, expires_at = ? WHERE session_id = ?",
                    LocalDateTime.now(), LocalDateTime.now().plusMinutes(idleTimeoutMinutes), sessionId);
        } catch (Exception ex) {
            log.debug("AI lease touch failed for {}: {}", sessionId, ex.getMessage());
        }
    }

    /**
     * Releases the student's lease. Idempotent (no-op when no lease exists).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void releaseSession(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        int deleted = jdbcTemplate.update("DELETE FROM ai_capacity_leases WHERE session_id = ?", sessionId);
        if (deleted > 0) {
            log.info("Released AI capacity lease for session {}", sessionId);
        }
    }

    /**
     * Releases every lease the student holds. Used to self-heal a stale lease on
     * an already-terminated session (e.g. a cascade-deleted session row whose
     * synchronous release never ran) before re-admitting the student.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void releaseStudentLeases(Long studentId) {
        if (studentId == null) {
            return;
        }
        int deleted = jdbcTemplate.update("DELETE FROM ai_capacity_leases WHERE student_id = ?", studentId);
        if (deleted > 0) {
            log.info("Released {} stale AI capacity lease(s) for student {}", deleted, studentId);
        }
    }

    /**
     * Returns the current number of active AI capacity leases.
     */
    public int getActiveLeaseCount() {
        try {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM ai_capacity_leases", Integer.class);
            return count != null ? count : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Reconcile sweep — the safety net that guarantees no lease can permanently leak:
     *  1. Hard-expired leases (exam abandoned pre-approval regression) are dropped.
     *  2. Leases whose database proctoring session is no longer active are dropped
     *     (the terminal handlers release synchronously; this reaps cascade-deleted
     *     sessions and any release that was skipped).
     * Dropped leases also trigger a best-effort engine stop so the AI store releases
     * its slot too.
     */
    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void reconcileLeases() {
        try {
            LocalDateTime now = LocalDateTime.now();
            List<String> expiredOrStale = jdbcTemplate.query(
                    "SELECT l.session_id FROM ai_capacity_leases l " +
                            "WHERE l.expires_at < ? " +
                            "   OR NOT EXISTS (" +
                            "       SELECT 1 FROM proctoring_sessions s " +
                            "       WHERE s.session_id = l.session_id AND s.status IN (" + ACTIVE_SESSION_STATUSES + "))",
                    (rs, rowNum) -> rs.getString(1),
                    now);
            if (expiredOrStale.isEmpty()) {
                return;
            }
            int removed = jdbcTemplate.update(
                    "DELETE l FROM ai_capacity_leases l " +
                            "WHERE l.expires_at < ? " +
                            "   OR NOT EXISTS (" +
                            "       SELECT 1 FROM proctoring_sessions s " +
                            "       WHERE s.session_id = l.session_id AND s.status IN (" + ACTIVE_SESSION_STATUSES + "))",
                    now);
            log.info("AI capacity reconcile removed {} stale lease(s) of {} (expired/orphaned): {}",
                    removed, expiredOrStale.size(), expiredOrStale);
            // The engine's own session store is a soft cache beneath the DB lease;
            // drop the engine slot too so its MAX_SESSIONS budget stays in sync.
            // The engine call is deliberately unguarded here (the lease itself is
            // gone, so there is nothing to protect) and failure-tolerant.
            for (String sessionId : expiredOrStale) {
                try {
                    aiProctoringGateway.stopProctoringSession(sessionId);
                } catch (Exception ex) {
                    log.debug("AI stop during reconcile failed for {}: {}", sessionId, ex.getMessage());
                }
            }
        } catch (Exception ex) {
            log.warn("AI capacity reconcile failed: {}", ex.getMessage());
        }
    }
}