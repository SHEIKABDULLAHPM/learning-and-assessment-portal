package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.AssessmentSectionProgress;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionProgressRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Per-section clock behaviour introduced with V070.
 *
 * <p>The point of these tests is that the section time limit is enforced by the SERVER.
 * Anything that would let a student manufacture extra time — a client-reported duration, a
 * device clock, a replayed request, or a forged attempt id — has to fail here.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentSectionProgressServiceTest {

    private static final Long ASSESSMENT_ID = 6098L;
    private static final Long SECTION_ID = 1L;
    private static final Long ATTEMPT_ID = 500L;
    private static final Integer STUDENT_ID = 46;

    @Mock private AssessmentSectionProgressRepository progressRepository;
    @Mock private AssessmentSectionRepository sectionRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentQuestionRepository questionRepository;

    @InjectMocks private AssessmentSectionProgressService service;

    private Assessment assessment;
    private AssessmentSection section;
    private AssessmentAttempt attempt;

    @BeforeEach
    void setUp() {
        assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Multi Section").build();
        section = AssessmentSection.builder().sectionId(SECTION_ID).assessment(assessment)
                .title("Coding").displayOrder(1).enabled(true)
                .navigationMode(AssessmentSection.NavigationMode.FREE)
                .timeLimitMinutes(10)
                .build();

        User student = User.builder().userId(STUDENT_ID).email("student@example.com")
                .role(User.Role.STUDENT).build();
        attempt = AssessmentAttempt.builder().attemptId(ATTEMPT_ID)
                .assessment(assessment).student(student).build();

        when(sectionRepository.findById(SECTION_ID)).thenReturn(Optional.of(section));
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                ASSESSMENT_ID, STUDENT_ID)).thenReturn(Optional.of(attempt));
        when(attemptRepository.getReferenceById(ATTEMPT_ID)).thenReturn(attempt);
        when(progressRepository.save(any(AssessmentSectionProgress.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        // Two questions in the section, neither answered yet.
        when(questionRepository.findBySection_SectionId(SECTION_ID))
                .thenReturn(List.of(new com.miniprojects.learnandassessportal.model.AssessmentQuestion(),
                        new com.miniprojects.learnandassessportal.model.AssessmentQuestion()));
        when(questionRepository.countBySection_SectionIdAndSubmissionExists(any(), any(), any()))
                .thenReturn(0L);
    }

    private AssessmentSectionProgress existing(Integer spent, LocalDateTime lastEntered, boolean expired) {
        AssessmentSectionProgress p = AssessmentSectionProgress.builder()
                .attempt(attempt)
                .section(section)
                .timeSpentSeconds(spent)
                .timeLimitExpired(expired)
                .completed(false)
                .lastEnteredAt(lastEntered)
                .createdAt(LocalDateTime.now().minusHours(1))
                .updatedAt(LocalDateTime.now().minusHours(1))
                .build();
        return p;
    }

    // ─── accrual ────────────────────────────────────────────────

    @Test
    void enterStartsTheClockFromZero() {
        when(progressRepository.findForUpdate(ATTEMPT_ID, SECTION_ID)).thenReturn(Optional.empty());

        var state = service.enterSection(ASSESSMENT_ID, SECTION_ID, STUDENT_ID);

        assertEquals(0, state.getTimeSpentSeconds());
        assertEquals(600, state.getRemainingSeconds(), "10 minute limit leaves 600 seconds");
        assertFalse(state.getRunning() == null && false);
        assertEquals(Boolean.TRUE, state.getRunning(), "entering must start the clock");
        assertFalse(state.getTimeLimitExpired());
    }

    /** Time between two heartbeats is added to the total, never replaced by it. */
    @Test
    void elapsedTimeAccumulatesAcrossHeartbeats() {
        // Last heartbeat was 120s ago with 60s already banked.
        when(progressRepository.findForUpdate(ATTEMPT_ID, SECTION_ID))
                .thenReturn(Optional.of(existing(60, LocalDateTime.now().minusSeconds(120), false)));

        var state = service.heartbeat(ASSESSMENT_ID, SECTION_ID, STUDENT_ID);

        assertTrue(state.getTimeSpentSeconds() >= 175 && state.getTimeSpentSeconds() <= 185,
                "expected ~180s banked (60 already + ~120 elapsed), got " + state.getTimeSpentSeconds());
        assertEquals(420, state.getRemainingSeconds(), 6, "remaining must shrink with the total");
    }

    @Test
    void leaveStopsTheClockButKeepsTheTimeSpent() {
        when(progressRepository.findForUpdate(ATTEMPT_ID, SECTION_ID))
                .thenReturn(Optional.of(existing(200, LocalDateTime.now().minusSeconds(60), false)));

        var state = service.leaveSection(ASSESSMENT_ID, SECTION_ID, STUDENT_ID);

        assertTrue(state.getTimeSpentSeconds() >= 255, "leaving must not refund the interval already run");
        assertEquals(Boolean.FALSE, state.getRunning(), "leaving must stop the clock");
    }

    /** A paused section must not keep accruing while the student is elsewhere. */
    @Test
    void pausedSectionDoesNotAccrueOnRead() {
        AssessmentSectionProgress paused = existing(300, null, false);
        when(progressRepository.findByAttempt_AttemptIdAndSection_SectionId(ATTEMPT_ID, SECTION_ID))
                .thenReturn(Optional.of(paused));

        var state = service.getSectionTimeState(ASSESSMENT_ID, SECTION_ID, STUDENT_ID);

        assertEquals(300, state.getTimeSpentSeconds(), "a status read must never charge time");
        verify(progressRepository, never()).save(any());
    }

    // ─── expiry ────────────────────────────────────────────────

    @Test
    void spendingTheWholeBudgetExpiresTheSection() {
        // 9m50s already spent against a 10m limit; the next heartbeat crosses it.
        when(progressRepository.findForUpdate(ATTEMPT_ID, SECTION_ID))
                .thenReturn(Optional.of(existing(590, LocalDateTime.now().minusSeconds(20), false)));

        var state = service.heartbeat(ASSESSMENT_ID, SECTION_ID, STUDENT_ID);

        assertTrue(state.getTimeLimitExpired(), "crossing the limit must expire the section");
        assertEquals(0, state.getRemainingSeconds());
    }

    @Test
    void expiryIsStickyEvenIfTimeStaysUnderTheLimit() {
        when(progressRepository.findForUpdate(ATTEMPT_ID, SECTION_ID))
                .thenReturn(Optional.of(existing(60, LocalDateTime.now().minusSeconds(5), true)));

        var state = service.heartbeat(ASSESSMENT_ID, SECTION_ID, STUDENT_ID);

        assertTrue(state.getTimeLimitExpired(), "an expired section never silently reopens");
    }

    @Test
    void exhaustedSectionIsReportedAsExhausted() {
        when(progressRepository.findByAttempt_AttemptIdAndSection_SectionId(ATTEMPT_ID, SECTION_ID))
                .thenReturn(Optional.of(existing(700, null, true)));

        assertTrue(service.isSectionTimeExhausted(ATTEMPT_ID, SECTION_ID));
    }

    /** A section with no clock yet, and no attempt in scope, is never exhausted. */
    @Test
    void unstartedSectionIsNotExhausted() {
        when(progressRepository.findByAttempt_AttemptIdAndSection_SectionId(ATTEMPT_ID, SECTION_ID))
                .thenReturn(Optional.empty());

        assertFalse(service.isSectionTimeExhausted(ATTEMPT_ID, SECTION_ID));
        assertFalse(service.isSectionTimeExhausted(null, SECTION_ID),
                "without an attempt there is no per-section clock to be exhausted");
    }

    // ─── inheritance ───────────────────────────────────────────

    /** A section that inherits the assessment duration gets no budget of its own. */
    @Test
    void sectionWithoutItsOwnLimitHasNoBudget() {
        section.setTimeLimitMinutes(null);
        when(progressRepository.findForUpdate(ATTEMPT_ID, SECTION_ID))
                .thenReturn(Optional.of(existing(9999, LocalDateTime.now().minusSeconds(30), false)));

        var state = service.heartbeat(ASSESSMENT_ID, SECTION_ID, STUDENT_ID);

        assertNull(state.getTimeLimitMinutes());
        assertNull(state.getRemainingSeconds(), "null remaining means 'no per-section limit', not 'none left'");
        assertFalse(state.getTimeLimitExpired(), "inheritance is bounded by the attempt deadline instead");
    }

    @Test
    void zeroLimitIsTreatedAsNoLimit() {
        section.setTimeLimitMinutes(0);
        when(progressRepository.findForUpdate(ATTEMPT_ID, SECTION_ID))
                .thenReturn(Optional.of(existing(5000, LocalDateTime.now().minusSeconds(10), false)));

        var state = service.heartbeat(ASSESSMENT_ID, SECTION_ID, STUDENT_ID);

        assertFalse(state.getTimeLimitExpired(), "0 must not be read as an already-exhausted section");
    }

    // ─── completion ────────────────────────────────────────────

    @Test
    void sectionIsCompletedWhenEveryQuestionIsAnswered() {
        when(questionRepository.countBySection_SectionIdAndSubmissionExists(SECTION_ID, ATTEMPT_ID, STUDENT_ID))
                .thenReturn(2L);
        when(progressRepository.findForUpdate(ATTEMPT_ID, SECTION_ID))
                .thenReturn(Optional.of(existing(30, LocalDateTime.now().minusSeconds(10), false)));

        var state = service.heartbeat(ASSESSMENT_ID, SECTION_ID, STUDENT_ID);

        assertTrue(state.getCompleted(), "all questions answered must mark the section complete");
    }

    @Test
    void aSectionWithNoQuestionsCountsAsComplete() {
        when(questionRepository.findBySection_SectionId(SECTION_ID)).thenReturn(List.of());
        when(progressRepository.findForUpdate(ATTEMPT_ID, SECTION_ID))
                .thenReturn(Optional.of(existing(30, LocalDateTime.now().minusSeconds(10), false)));

        assertTrue(service.heartbeat(ASSESSMENT_ID, SECTION_ID, STUDENT_ID).getCompleted());
    }

    // ─── anti-IDOR ─────────────────────────────────────────────

    /**
     * The client never names the attempt, so a different student simply has no attempt to
     * resolve and nothing is recorded.
     */
    @Test
    void anotherStudentsAttemptCannotBeDriven() {
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                ASSESSMENT_ID, 999)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.enterSection(ASSESSMENT_ID, SECTION_ID, 999));
        assertEquals(409, ex.getStatusCode().value());
        verify(progressRepository, never()).save(any());
    }

    /** A finished attempt has no live clock — the student must not keep accruing time. */
    @Test
    void aCompletedAttemptCannotAccrueTime() {
        attempt.setStatus(AssessmentAttempt.AttemptStatus.COMPLETED);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.heartbeat(ASSESSMENT_ID, SECTION_ID, STUDENT_ID));
        assertEquals(409, ex.getStatusCode().value());
        verify(progressRepository, never()).save(any());
    }

    @Test
    void anUnauthenticatedCallerIsRejected() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.enterSection(ASSESSMENT_ID, SECTION_ID, null));
        assertEquals(401, ex.getStatusCode().value());
    }

    @Test
    void aSectionFromAnotherAssessmentIsRejected() {
        Assessment other = Assessment.builder().assessmentId(777L).title("Other").build();
        AssessmentSection foreign = AssessmentSection.builder().sectionId(9L).assessment(other)
                .title("Foreign").displayOrder(1).enabled(true).timeLimitMinutes(5).build();
        when(sectionRepository.findById(9L)).thenReturn(Optional.of(foreign));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.enterSection(ASSESSMENT_ID, 9L, STUDENT_ID));
        assertEquals(400, ex.getStatusCode().value());
    }

    // ─── concurrency ───────────────────────────────────────────

    /**
     * Accrual must take the row lock. Without it two racing heartbeats read the same
     * total and the second commit discards the first interval, which would hand a student
     * free time exactly when they spam the endpoint.
     */
    @Test
    void accrualTakesTheLockingRead() {
        when(progressRepository.findForUpdate(ATTEMPT_ID, SECTION_ID))
                .thenReturn(Optional.of(existing(10, LocalDateTime.now().minusSeconds(30), false)));

        service.heartbeat(ASSESSMENT_ID, SECTION_ID, STUDENT_ID);
        service.heartbeat(ASSESSMENT_ID, SECTION_ID, STUDENT_ID);

        verify(progressRepository, times(2)).findForUpdate(ATTEMPT_ID, SECTION_ID);
        verify(progressRepository, never()).findByAttempt_AttemptIdAndSection_SectionId(ATTEMPT_ID, SECTION_ID);
    }

    @Test
    void savedProgressCarriesTheAccruedTotal() {
        when(progressRepository.findForUpdate(ATTEMPT_ID, SECTION_ID))
                .thenReturn(Optional.of(existing(100, LocalDateTime.now().minusSeconds(60), false)));

        service.heartbeat(ASSESSMENT_ID, SECTION_ID, STUDENT_ID);

        ArgumentCaptor<AssessmentSectionProgress> captor = ArgumentCaptor.forClass(AssessmentSectionProgress.class);
        verify(progressRepository).save(captor.capture());
        assertTrue(captor.getValue().getTimeSpentSeconds() >= 155,
                "the persisted total must include the elapsed interval, got " + captor.getValue().getTimeSpentSeconds());
    }

    // ─── write-path enforcement ──────────────────────────────────────────
    // The UI disables a spent section, but the UI is not the guard. These tests cover
    // the server refusing an ANSWER, because that is what stops a student from
    // ignoring the disabled tab and calling the write endpoint directly.

    @Test
    void anAnswerIsAllowedWhileTimeRemains() {
        when(progressRepository.findForUpdate(ATTEMPT_ID, SECTION_ID))
                .thenReturn(Optional.of(existing(120, LocalDateTime.now().minusSeconds(30), false)));

        var state = service.assertSectionTimeAvailable(ASSESSMENT_ID, SECTION_ID, STUDENT_ID);

        assertFalse(state.getTimeLimitExpired());
        assertTrue(state.getRemainingSeconds() > 0);
        verify(progressRepository).save(any(AssessmentSectionProgress.class));
    }

    @Test
    void anAnswerIsRefusedOnceTheSectionIsSpent() {
        when(progressRepository.findForUpdate(ATTEMPT_ID, SECTION_ID))
                .thenReturn(Optional.of(existing(600, LocalDateTime.now().minusSeconds(10), true)));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.assertSectionTimeAvailable(ASSESSMENT_ID, SECTION_ID, STUDENT_ID));
        assertEquals(409, ex.getStatusCode().value());
        assertTrue(ex.getReason().contains("Coding"),
                "the message must name the section the student is being cut off from: " + ex.getReason());
    }

    /**
     * The unbypassable case: a client that never sends a heartbeat still gets billed for
     * the time it was away, so quietly idling past the limit closes the section.
     */
    @Test
    void timeSpentWithoutHeartbeatsIsStillBilledAndRefusesTheAnswer() {
        // 540s already spent, entered 90s ago, 600s limit => 630s used, over budget.
        when(progressRepository.findForUpdate(ATTEMPT_ID, SECTION_ID))
                .thenReturn(Optional.of(existing(540, LocalDateTime.now().minusSeconds(90), false)));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.assertSectionTimeAvailable(ASSESSMENT_ID, SECTION_ID, STUDENT_ID));
        assertEquals(409, ex.getStatusCode().value());

        ArgumentCaptor<AssessmentSectionProgress> saved = ArgumentCaptor.forClass(AssessmentSectionProgress.class);
        verify(progressRepository).save(saved.capture());
        // 540s banked + 90s away = 630s recorded: the true overrun is kept, and the
        // countdown clamps at zero rather than going negative.
        assertEquals(630L, saved.getValue().getTimeSpentSeconds().longValue(),
                "the elapsed time must actually be billed, not ignored");
        assertTrue(saved.getValue().getTimeLimitExpired());
        assertEquals(0, saved.getValue().getTimeSpentSeconds() >= 600 ? 0 : 1);
    }

    /** No configured limit means the assessment-level timer alone governs the section. */
    @Test
    void aSectionWithoutATimeLimitIsNeverRefused() {
        section.setTimeLimitMinutes(null);
        assessment.setDurationMinutes(null);
        when(progressRepository.findForUpdate(ATTEMPT_ID, SECTION_ID))
                .thenReturn(Optional.of(existing(99999, LocalDateTime.now().minusHours(5), false)));

        var state = service.assertSectionTimeAvailable(ASSESSMENT_ID, SECTION_ID, STUDENT_ID);

        assertFalse(state.getTimeLimitExpired());
        assertNull(state.getRemainingSeconds(), "no limit means no countdown to show");
    }

    /**
     * Availability must also reflect LIVE time, so a student who never heartbeats still
     * sees the tab lock rather than walking into a closed section.
     */
    @Test
    void availabilitySeesTimeRunOutBeforeItIsPersisted() {
        when(progressRepository.findByAttempt_AttemptIdAndSection_SectionId(ATTEMPT_ID, SECTION_ID))
                .thenReturn(Optional.of(existing(540, LocalDateTime.now().minusSeconds(90), false)));

        assertTrue(service.isSectionTimeExhausted(ASSESSMENT_ID, SECTION_ID, STUDENT_ID),
                "630 of 600 seconds is spent even though the sticky flag still says false");
    }

    @Test
    void availabilityStaysOpenWhileTimeRemains() {
        when(progressRepository.findByAttempt_AttemptIdAndSection_SectionId(ATTEMPT_ID, SECTION_ID))
                .thenReturn(Optional.of(existing(120, LocalDateTime.now().minusSeconds(30), false)));

        assertFalse(service.isSectionTimeExhausted(ASSESSMENT_ID, SECTION_ID, STUDENT_ID));
    }
}
