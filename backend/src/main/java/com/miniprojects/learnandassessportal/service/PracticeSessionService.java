package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.practice.PracticeSessionResponse;
import com.miniprojects.learnandassessportal.model.PracticeSession;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.PracticeSessionRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Server-side practice sessions (STU-A10).
 *
 * <p><b>What this replaces.</b> The practice arena's entry gate lived in
 * {@code sessionStorage.practice_started}. The server could not see it, so the
 * ungraded-but-real code-execution endpoints ({@code POST .../run},
 * {@code POST .../submit}) accepted work from any authenticated student, whether or not
 * they had "started" practice, and the session ended whenever the browser decided to
 * forget a key. This service makes the session a row the server owns.</p>
 *
 * <p><b>Bounded by the clock, not the tab.</b> A session expires a fixed number of hours
 * after it started ({@code practice.session.max-hours}, default 8). Expiry is evaluated
 * lazily on the next call that needs the session, which is enough: nothing else reads
 * it.</p>
 *
 * <p>Instructors and admins are deliberately unaffected — they may run and submit
 * reference solutions against the practice bank and are not required to open a practice
 * session to do it.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PracticeSessionService {

    private final PracticeSessionRepository sessionRepository;
    private final UserRepository userRepository;

    /** Hard bound on a session. Long enough for a real practice sitting, short enough to be a bound. */
    @Value("${practice.session.max-hours:8}")
    private int maxSessionHours;

    private int normalizedMaxHours() {
        return this.maxSessionHours > 0 ? this.maxSessionHours : 8;
    }

    /**
     * Opens a practice session, or returns the one already open.
     *
     * <p>Idempotent on purpose: a reload, a second tab or a re-render must not create a
     * second session or reset the clock. An ACTIVE session past its expiry is closed and
     * replaced, so a stale row can never silently keep granting execution.</p>
     */
    @Transactional
    public PracticeSessionResponse startSession(Integer userId) {
        User user = this.userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        Optional<PracticeSession> latest =
                this.sessionRepository.findFirstByUser_UserIdOrderByStartedAtDescSessionIdDesc(userId);
        if (latest.isPresent() && latest.get().getStatus() == PracticeSession.Status.ACTIVE) {
            PracticeSession existing = latest.get();
            if (!isExpired(existing)) {
                return toResponse(existing);
            }
            close(existing, "EXPIRED");
        }

        LocalDateTime now = LocalDateTime.now();
        PracticeSession session = this.sessionRepository.save(PracticeSession.builder()
                .user(user)
                .status(PracticeSession.Status.ACTIVE)
                .startedAt(now)
                .lastActivityAt(now)
                .build());
        return toResponse(session);
    }

    /** The open session, if there is a live one; empty otherwise. Read-only. */
    @Transactional(readOnly = true)
    public Optional<PracticeSessionResponse> currentSession(Integer userId) {
        return this.sessionRepository
                .findFirstByUser_UserIdOrderByStartedAtDescSessionIdDesc(userId)
                .filter(s -> s.getStatus() == PracticeSession.Status.ACTIVE && !isExpired(s))
                .map(this::toResponse);
    }

    /**
     * Requires a live practice session and records activity against it.
     *
     * <p>This is the enforcement point for {@code run}/{@code submit}. A missing or
     * expired session answers 403 with an actionable message rather than a bare
     * rejection, and the expired row is closed so it cannot linger as "ACTIVE".</p>
     */
    @Transactional
    public void requireActiveSession(Integer userId) {
        PracticeSession session = this.sessionRepository
                .findFirstByUser_UserIdOrderByStartedAtDescSessionIdDesc(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Start a practice session before running or submitting code."));

        if (session.getStatus() != PracticeSession.Status.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Your practice session has ended. Start a new practice session to continue.");
        }
        if (isExpired(session)) {
            close(session, "EXPIRED");
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Your practice session has expired. Start a new practice session to continue.");
        }
        session.setLastActivityAt(LocalDateTime.now());
        this.sessionRepository.save(session);
    }

    /** Ends every open session for the student. Idempotent; returns how many were closed. */
    @Transactional
    public int endSession(Integer userId) {
        List<PracticeSession> open = this.sessionRepository
                .findByUser_UserIdAndStatus(userId, PracticeSession.Status.ACTIVE);
        int closed = 0;
        for (PracticeSession session : open) {
            close(session, "STUDENT_EXIT");
            closed++;
        }
        return closed;
    }

    private boolean isExpired(PracticeSession session) {
        if (session.getStartedAt() == null) {
            return true;
        }
        return LocalDateTime.now().isAfter(session.getStartedAt().plusHours(normalizedMaxHours()));
    }

    private void close(PracticeSession session, String reason) {
        session.setStatus(PracticeSession.Status.ENDED);
        session.setEndedAt(LocalDateTime.now());
        session.setEndReason(reason);
        this.sessionRepository.save(session);
    }

    private PracticeSessionResponse toResponse(PracticeSession session) {
        LocalDateTime expiresAt = session.getStartedAt() != null
                ? session.getStartedAt().plusHours(normalizedMaxHours())
                : null;
        return new PracticeSessionResponse(
                session.getSessionId(),
                session.getStatus() != null ? session.getStatus().name() : null,
                session.getStartedAt(),
                session.getLastActivityAt(),
                expiresAt);
    }
}
