package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.AssessmentSectionProgress;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionProgressRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Enforces the per-section time limit introduced in V070.
 *
 * <p>V069 made every section independently configurable, including
 * {@code time_limit_minutes}, but that column could not be enforced because the only
 * clock in the system was the assessment-wide {@code attempt.deadline_at}. This service
 * supplies the missing per-section clock.</p>
 *
 * <h2>Why the clock is server-authoritative</h2>
 * <p>Time is never taken from the client. Each call accrues the interval between the
 * stored {@code last_entered_at} and the server's own {@code now}, so editing browser
 * state, changing the device clock, or replaying requests cannot grant extra time.
 * {@code last_entered_at} is cleared on leave, so a student who navigates to another
 * section is not charged for time spent there — and, crucially, is not credited with it
 * either, which keeps a paused section from being completed by simply walking away.</p>
 *
 * <h2>Inheritance</h2>
 * <p>A section with {@code time_limit_minutes = NULL} inherits the assessment duration
 * and therefore has no separate budget: it is bounded by the attempt deadline alone.
 * Only a section with its own positive limit gets its own clock.</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AssessmentSectionProgressService {

    private final AssessmentSectionProgressRepository progressRepository;
    private final AssessmentSectionRepository sectionRepository;
    private final AssessmentAttemptRepository attemptRepository;
    private final AssessmentQuestionRepository questionRepository;

    /**
     * Marks the student as being inside a section and starts (or continues) its clock.
     * Accrues any time owed since the last call first, so a refresh mid-section does not
     * hand back the elapsed time.
     */
    @Transactional
    public SectionTimeState enterSection(Long assessmentId, Long sectionId, Integer studentId) {
        LoadedClock clock = loadAndAccrue(assessmentId, sectionId, studentId);
        if (clock.settled()) {
            return stateOf(clock);
        }
        clock.progress().setLastEnteredAt(LocalDateTime.now());
        return toState(progressRepository.save(clock.progress()), clock.section());
    }

    /**
     * Charges elapsed time without changing whether the student is inside the section.
     * Used by the exam UI's periodic tick so the countdown reflects the server's view even
     * if the student never leaves the section.
     */
    @Transactional
    public SectionTimeState heartbeat(Long assessmentId, Long sectionId, Integer studentId) {
        LoadedClock clock = loadAndAccrue(assessmentId, sectionId, studentId);
        if (clock.settled()) {
            return stateOf(clock);
        }
        return toState(progressRepository.save(clock.progress()), clock.section());
    }

    /**
     * Stops the clock. Time spent in this section stays spent — leaving does not refund
     * the budget, it only stops further accrual.
     */
    @Transactional
    public SectionTimeState leaveSection(Long assessmentId, Long sectionId, Integer studentId) {
        LoadedClock clock = loadAndAccrue(assessmentId, sectionId, studentId);
        if (clock.settled()) {
            return stateOf(clock);
        }
        clock.progress().setLastEnteredAt(null);
        return toState(progressRepository.save(clock.progress()), clock.section());
    }

    /**
     * Read-only view of a section's clock. Does not accrue: a plain status poll must never
     * charge the student for the time they spent reading the response.
     */
    @Transactional(readOnly = true)
    public SectionTimeState getSectionTimeState(Long assessmentId, Long sectionId, Integer studentId) {
        AssessmentSection section = requireSection(assessmentId, sectionId);
        AssessmentAttempt attempt = requireCurrentAttempt(assessmentId, studentId);
        requireSectionMatchesAssessment(section, attempt);
        return progressRepository.findByAttempt_AttemptIdAndSection_SectionId(attempt.getAttemptId(), sectionId)
                .map(p -> toState(p, section))
                .orElseGet(() -> SectionTimeState.fresh(section));
    }

    /**
     * True when the student has spent the section's whole budget on this attempt.
     *
     * <p>Deliberately a snapshot read with no accrual: this is a gate, not a heartbeat, and
     * a gate that silently charged time would make a read look like activity. A section
     * with no configured limit is never exhausted by this path — it is bounded by the
     * attempt deadline instead.</p>
     */
    @Transactional(readOnly = true)
    public boolean isSectionTimeExhausted(Long attemptId, Long sectionId) {
        if (attemptId == null) {
            return false;
        }
        return progressRepository.findByAttempt_AttemptIdAndSection_SectionId(attemptId, sectionId)
                .map(p -> p.getTimeLimitExpired())
                .orElse(false);
    }

    /**
     * True when this student's current attempt has spent the section's whole budget.
     *
     * <p>Unlike the raw sticky-flag read this also honours LIVE elapsed time, so a section
     * shows as spent the moment its budget runs out rather than only after the next
     * heartbeat happens to persist it. A client that simply stops beating the clock
     * therefore still sees the section lock.</p>
     */
    @Transactional(readOnly = true)
    public boolean isSectionTimeExhausted(Long assessmentId, Long sectionId, Integer studentId) {
        return attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, studentId)
                .filter(this::isActiveAttempt)
                .map(a -> {
                    if (this.isSectionTimeExhausted(a.getAttemptId(), sectionId)) {
                        return true;
                    }
                    // Settled attempts are frozen: no live elapsed time is charged after
                    // submission, so only the stored sticky flag can report exhaustion.
                    if (this.isSettledAttempt(a)) {
                        return false;
                    }
                    AssessmentSectionProgress p = progressRepository
                            .findByAttempt_AttemptIdAndSection_SectionId(a.getAttemptId(), sectionId)
                            .orElse(null);
                    return p != null && this.hasLiveTimeRunOut(p, LocalDateTime.now());
                })
                .orElse(false);
    }

    /**
     * The student's own live attempt for this assessment, resolved on the server.
     *
     * <p>Section state is a property of the attempt the student is currently sitting, so it
     * must be derived from the session rather than taken from the request. A client that
     * sends no attempt — or another student's attempt — is answered from this student's real
     * attempt, which is what keeps the availability read and the write guard agreeing with
     * each other.</p>
     *
     * @return the active attempt id, or null when the student has no live attempt
     */
    @Transactional(readOnly = true)
    public Long resolveActiveAttemptId(Long assessmentId, Integer studentId) {
        if (assessmentId == null || studentId == null) {
            return null;
        }
        return attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, studentId)
                .filter(this::isActiveAttempt)
                .map(a -> a.getAttemptId())
                .orElse(null);
    }

    /**
     * Charges any elapsed time against the section and refuses the write once the budget
     * is gone. Called on every answer submission, which is what makes a per-section limit
     * real: a client cannot keep answering a closed section by ignoring the UI, because
     * the time it spent away is billed here even if it never sent a heartbeat.
     */
    @Transactional
    public SectionTimeState assertSectionTimeAvailable(Long assessmentId, Long sectionId, Integer studentId) {
        LoadedClock clock = loadAndAccrue(assessmentId, sectionId, studentId);
        // A settled paper never gets a new section verdict: the attempt was submitted (or
        // is evaluating), so the clock is frozen and the write path's own SUBMITTED/
        // EVALUATING guard is the one that refuses further answers — with a message about
        // the submission, not a misleading "section time is up" 409.
        if (clock.settled()) {
            return stateOf(clock);
        }
        progressRepository.save(clock.progress());
        if (clock.progress().getTimeLimitExpired()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Time is up for section \"" + clock.section().getTitle() + "\". You can no longer answer its questions.");
        }
        return toState(clock.progress(), clock.section());
    }

    /**
     * The section's configured budget in seconds, falling back to the assessment default,
     * or null when neither sets one (meaning "no per-section limit").
     */
    private Long effectiveTimeLimitSeconds(AssessmentSectionProgress p) {
        AssessmentSection section = p.getSection();
        Integer minutes = section != null && section.getTimeLimitMinutes() != null
                ? section.getTimeLimitMinutes()
                : (section != null && section.getAssessment() != null
                        ? section.getAssessment().getDurationMinutes()
                        : null);
        return minutes == null || minutes <= 0 ? null : minutes.longValue() * 60L;
    }

    /** Live (not yet persisted) exhaustion test, used for read-only availability checks. */
    private boolean hasLiveTimeRunOut(AssessmentSectionProgress p, LocalDateTime now) {
        if (p.getTimeLimitExpired()) {
            return true;
        }
        if (p.getLastEnteredAt() == null) {
            return false;
        }
        Long limit = effectiveTimeLimitSeconds(p);
        if (limit == null || limit <= 0) {
            return false; // no per-section limit configured
        }
        long spent = p.getTimeSpentSeconds() != null ? p.getTimeSpentSeconds() : 0L;
        long sinceLastEnter = Math.max(0L,
                java.time.Duration.between(p.getLastEnteredAt(), now).getSeconds());
        return spent + sinceLastEnter >= limit;
    }

    /** Every clock belonging to one attempt, for the exam shell's section list. */
    @Transactional(readOnly = true)
    public List<SectionTimeState> listSectionTimeStates(Long assessmentId, Integer studentId) {
        AssessmentAttempt attempt = requireCurrentAttempt(assessmentId, studentId);
        return sectionRepository.findByAssessment_AssessmentIdAndEnabledTrueOrderByDisplayOrderAsc(assessmentId)
                .stream()
                .map(section -> progressRepository
                        .findByAttempt_AttemptIdAndSection_SectionId(attempt.getAttemptId(), section.getSectionId())
                        .map(p -> toState(p, section))
                        .orElseGet(() -> SectionTimeState.fresh(section)))
                .toList();
    }

    // ─── internals ──────────────────────────────────────────────

    /**
     * A clock row plus whether the attempt it belongs to has already been settled.
     * A settled paper is read-only: {@code progress} may be null when no row exists yet.
     */
    private record LoadedClock(AssessmentSectionProgress progress, AssessmentSection section, boolean settled) {
    }

    /**
     * Resolves the clock row under a pessimistic lock, accruing everything owed since
     * {@code last_entered_at} and re-evaluating expiry.
     *
     * <p>Once the attempt is SUBMITTED/EVALUATING the paper can no longer change, so the
     * clock is frozen: no accrual, no {@code last_entered_at} rewrite, no completion
     * re-derivation and no expiry flip. The stored state is returned as-is so heartbeats
     * that arrive while the result is being graded cannot keep charging (or stop) time on
     * a submitted attempt, and the caller's last values survive.</p>
     */
    private LoadedClock loadAndAccrue(Long assessmentId, Long sectionId, Integer studentId) {
        AssessmentSection section = requireSection(assessmentId, sectionId);
        AssessmentAttempt attempt = requireCurrentAttempt(assessmentId, studentId);
        requireSectionMatchesAssessment(section, attempt);
        Long attemptId = attempt.getAttemptId();

        if (isSettledAttempt(attempt)) {
            AssessmentSectionProgress stored = progressRepository
                    .findByAttempt_AttemptIdAndSection_SectionId(attemptId, sectionId)
                    .orElse(null);
            return new LoadedClock(stored, section, true);
        }

        LocalDateTime now = LocalDateTime.now();
        AssessmentSectionProgress progress = progressRepository
                .findForUpdate(attemptId, sectionId)
                .orElseGet(() -> AssessmentSectionProgress.builder()
                        .attempt(attemptRepository.getReferenceById(attemptId))
                        .section(section)
                        .timeSpentSeconds(0)
                        .timeLimitExpired(false)
                        .completed(false)
                        .lastEnteredAt(now)
                        .createdAt(now)
                        .updatedAt(now)
                        .build());

        if (progress.getTimeSpentSeconds() == null) {
            progress.setTimeSpentSeconds(0);
        }

        if (progress.getLastEnteredAt() != null) {
            long elapsed = Duration.between(progress.getLastEnteredAt(), now).getSeconds();
            if (elapsed > 0) {
                progress.setTimeSpentSeconds(progress.getTimeSpentSeconds() + (int) Math.min(elapsed, Integer.MAX_VALUE));
            }
            // Keep last_entered_at at the instant of accrual so the next call measures
            // only the new interval. This happens even when the clock is stopped below,
            // otherwise the same interval would be charged twice.
            progress.setLastEnteredAt(now);
        }

        if (!Boolean.TRUE.equals(progress.getCompleted())) {
            progress.setCompleted(deriveCompleted(section.getSectionId(), attemptId, studentId));
        }

        // Expiry is sticky and evaluated against the section's own limit only. A section
        // without a limit inherits the attempt deadline, so it is never expired here.
        if (!Boolean.TRUE.equals(progress.getTimeLimitExpired()) && section.getTimeLimitMinutes() != null
                && section.getTimeLimitMinutes() > 0) {
            long limitSeconds = section.getTimeLimitMinutes().longValue() * 60L;
            if (progress.getTimeSpentSeconds() >= limitSeconds) {
                progress.setTimeLimitExpired(true);
            }
        }
        progress.setUpdatedAt(now);
        return new LoadedClock(progress, section, false);
    }

    /** Stored-state view of a loaded clock; a settled attempt with no row reads as fresh. */
    private SectionTimeState stateOf(LoadedClock clock) {
        return clock.progress() == null
                ? SectionTimeState.fresh(clock.section())
                : toState(clock.progress(), clock.section());
    }

    private boolean deriveCompleted(Long sectionId, Long attemptId, Integer studentId) {
        List<AssessmentQuestion> sectionQuestions = questionRepository.findBySection_SectionId(sectionId);
        if (sectionQuestions.isEmpty()) {
            return true; // Nothing to answer in this section.
        }
        long submitted = questionRepository.countBySection_SectionIdAndSubmissionExists(sectionId, attemptId, studentId);
        return submitted >= sectionQuestions.size();
    }

    private AssessmentSection requireSection(Long assessmentId, Long sectionId) {
        AssessmentSection section = sectionRepository.findById(sectionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Section not found"));
        if (assessmentId != null
                && !section.getAssessment().getAssessmentId().equals(assessmentId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Section does not belong to this assessment");
        }
        return section;
    }

    /**
     * Resolves the student's CURRENT attempt for an assessment from their authenticated
     * identity.
     *
     * <p>The client never names the attempt. That removes the forgery surface entirely — a
     * tampered request cannot aim the clock at somebody else's attempt because the id is
     * never taken from input at all. A student also has at most one live attempt per
     * assessment, so "current" is unambiguous.</p>
     */
    private AssessmentAttempt requireCurrentAttempt(Long assessmentId, Integer studentId) {
        if (studentId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        AssessmentAttempt attempt = attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessmentId, studentId)
                .filter(this::isActiveAttempt)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "No active attempt for this assessment. Start the exam before tracking section time."));
        if (!attempt.getStudent().getUserId().equals(studentId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This attempt does not belong to you");
        }
        return attempt;
    }

    /** Mirrors AssessmentService.resolveCurrentAttempt's notion of a live attempt. */
    private boolean isActiveAttempt(AssessmentAttempt a) {
        AssessmentAttempt.AttemptStatus st = a.getStatus();
        return st == AssessmentAttempt.AttemptStatus.CREATED
                || st == AssessmentAttempt.AttemptStatus.ELIGIBLE
                || st == AssessmentAttempt.AttemptStatus.STARTED
                || st == AssessmentAttempt.AttemptStatus.IN_PROGRESS
                || st == AssessmentAttempt.AttemptStatus.SUBMITTED
                || st == AssessmentAttempt.AttemptStatus.EVALUATING;
    }

    /**
     * True once the attempt has been handed in. From that point the section clocks are
     * frozen — the paper cannot be changed, so neither accrual nor expiry may move.
     */
    private boolean isSettledAttempt(AssessmentAttempt a) {
        AssessmentAttempt.AttemptStatus st = a.getStatus();
        return st == AssessmentAttempt.AttemptStatus.SUBMITTED
                || st == AssessmentAttempt.AttemptStatus.EVALUATING;
    }

    private void requireSectionMatchesAssessment(AssessmentSection section, AssessmentAttempt attempt) {
        if (!attempt.getAssessment().getAssessmentId().equals(section.getAssessment().getAssessmentId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Attempt does not belong to this assessment");
        }
    }

    private SectionTimeState toState(AssessmentSectionProgress p, AssessmentSection section) {
        Integer limit = section.getTimeLimitMinutes();
        boolean limited = limit != null && limit > 0;
        int spent = p.getTimeSpentSeconds() == null ? 0 : p.getTimeSpentSeconds();
        // Integer, not int: a section that inherits the assessment duration has NO
        // remaining of its own, and that is null ("no per-section budget"), not 0.
        // The redundant limit != null repeats the limited guard explicitly so the
        // null-analysis sees the unboxing below is safe (limited already implies it).
        Integer remaining = limited && limit != null ? Math.max(0, limit * 60 - spent) : null;
        return SectionTimeState.builder()
                .sectionId(section.getSectionId())
                .sectionTitle(section.getTitle())
                .displayOrder(section.getDisplayOrder())
                .timeLimitMinutes(limited ? limit : null)
                .timeSpentSeconds(spent)
                .remainingSeconds(remaining)
                .timeLimitExpired(Boolean.TRUE.equals(p.getTimeLimitExpired()))
                .completed(Boolean.TRUE.equals(p.getCompleted()))
                .running(p.getLastEnteredAt() != null)
                .build();
    }

    /**
     * Client-facing view of one section's clock.
     *
     * <p>{@code remainingSeconds} is {@code null} when the section inherits the assessment
     * duration (no per-section budget), which is how the UI distinguishes "no limit" from
     * "zero minutes left".</p>
     */
    @lombok.Builder
    @lombok.Data
    public static class SectionTimeState {
        private Long sectionId;
        private String sectionTitle;
        private Integer displayOrder;
        private Integer timeLimitMinutes;
        private Integer timeSpentSeconds;
        private Integer remainingSeconds;
        private Boolean timeLimitExpired;
        private Boolean completed;
        private Boolean running;

        static SectionTimeState fresh(AssessmentSection section) {
            Integer limit = section.getTimeLimitMinutes();
            boolean limited = limit != null && limit > 0;
            return SectionTimeState.builder()
                    .sectionId(section.getSectionId())
                    .sectionTitle(section.getTitle())
                    .displayOrder(section.getDisplayOrder())
                    .timeLimitMinutes(limited ? limit : null)
                    .timeSpentSeconds(0)
                    .remainingSeconds(limited && limit != null ? limit * 60 : null)
                    .timeLimitExpired(false)
                    .completed(false)
                    .running(false)
                    .build();
        }
    }
}
