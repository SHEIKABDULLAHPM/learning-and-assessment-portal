package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentSlot;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSlotRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Lifecycle coverage for the per-attempt redesign (V035): attempt-limit
 * accounting, the non-destructive ALLOW_REATTEMPT / MARK_INVALID semantics, and
 * fresh-attempt creation at start after a prior attempt was disclaimed.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentAttemptLifecycleTest {

    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentSlotRepository slotRepository;
    @Mock private AssessmentResultRepository resultRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks private AssessmentService assessmentService;

    // ─── attemptsUsedForLimit ────────────────────────────────────

    @Test
    void attemptsUsedCountsFinishedAttemptsPlusExpiredNoShows() {
        Long testAssessmentId = 101L;
        Integer testStudentId = 7;
        when(attemptRepository.countByAssessment_AssessmentIdAndStudent_UserIdAndStatus(
                testAssessmentId, testStudentId, AssessmentAttempt.AttemptStatus.COMPLETED)).thenReturn(2L);
        when(slotRepository.countByAssessment_AssessmentIdAndStudent_UserIdAndStatus(
                testAssessmentId, testStudentId, AssessmentSlot.SlotStatus.EXPIRED)).thenReturn(1L);

        assertEquals(3L, assessmentService.attemptsUsedForLimit(testAssessmentId, testStudentId));
    }

    @Test
    void attemptsUsedIgnoresDisclaimedAttempts() {
        Long testAssessmentId = 102L;
        Integer testStudentId = 8;
        when(attemptRepository.countByAssessment_AssessmentIdAndStudent_UserIdAndStatus(
                testAssessmentId, testStudentId, AssessmentAttempt.AttemptStatus.COMPLETED)).thenReturn(0L);
        when(slotRepository.countByAssessment_AssessmentIdAndStudent_UserIdAndStatus(
                testAssessmentId, testStudentId, AssessmentSlot.SlotStatus.EXPIRED)).thenReturn(0L);

        // An INVALIDATED/ABANDONED attempt (instructor ALLOW_REATTEMPT override)
        // must NOT consume the limit — the count is only COMPLETED + EXPIRED.
        assertEquals(0L, assessmentService.attemptsUsedForLimit(testAssessmentId, testStudentId));
    }

    // ─── allowReattemptInvalidation (non-destructive) ─────────────

    @Test
    void reattemptOverrideInvalidatesAFinishedAttemptWithoutDeletingIt() {
        AssessmentAttempt completed = attempt(11, AssessmentAttempt.AttemptStatus.COMPLETED);
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                completed.getAssessment().getAssessmentId(), completed.getStudent().getUserId()))
                .thenReturn(Optional.of(completed));
        when(attemptRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AssessmentAttempt result = assessmentService.allowReattemptInvalidation(
                completed.getAssessment().getAssessmentId(), completed.getStudent().getUserId());

        assertEquals(AssessmentAttempt.AttemptStatus.INVALIDATED, result.getStatus());
        assertSame(completed, result);
        verify(attemptRepository).save(completed);
    }

    @Test
    void reattemptOverrideAbandonsAnInFlightAttempt() {
        AssessmentAttempt inFlight = attempt(12, AssessmentAttempt.AttemptStatus.STARTED);
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                inFlight.getAssessment().getAssessmentId(), inFlight.getStudent().getUserId()))
                .thenReturn(Optional.of(inFlight));
        when(attemptRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AssessmentAttempt result = assessmentService.allowReattemptInvalidation(
                inFlight.getAssessment().getAssessmentId(), inFlight.getStudent().getUserId());

        assertEquals(AssessmentAttempt.AttemptStatus.ABANDONED, result.getStatus());
    }

    @Test
    void reattemptOverrideConvertsTerminatedAttemptToInvalidated() {
        AssessmentAttempt terminated = attempt(13, AssessmentAttempt.AttemptStatus.TERMINATED);
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                terminated.getAssessment().getAssessmentId(), terminated.getStudent().getUserId()))
                .thenReturn(Optional.of(terminated));
        when(attemptRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AssessmentAttempt result = assessmentService.allowReattemptInvalidation(
                terminated.getAssessment().getAssessmentId(), terminated.getStudent().getUserId());

        // TERMINATED attempts are now converted to INVALIDATED so the student
        // can rebook — the instructor-approved reattempt reopens the booking gate.
        assertEquals(AssessmentAttempt.AttemptStatus.INVALIDATED, result.getStatus());
    }

    // ─── markAttemptInvalid ───────────────────────────────────────

    @Test
    void markAttemptInvalidSetsInvalidatedAndSaves() {
        AssessmentAttempt attempt = attempt(14, AssessmentAttempt.AttemptStatus.SUBMITTED);
        when(attemptRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assessmentService.markAttemptInvalid(attempt);

        assertEquals(AssessmentAttempt.AttemptStatus.INVALIDATED, attempt.getStatus());
        verify(attemptRepository).save(attempt);
    }

    @Test
    void markAttemptInvalidIsNullSafe() {
        assessmentService.markAttemptInvalid(null);
        verify(attemptRepository, never()).save(any());
    }

    // ─── resolveStartableAttempt ──────────────────────────────────

    @Test
    void terminalAttemptIsNotStartable() {
        AssessmentAttempt invalidated = attempt(15, AssessmentAttempt.AttemptStatus.INVALIDATED);
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                invalidated.getAssessment().getAssessmentId(), invalidated.getStudent().getUserId()))
                .thenReturn(Optional.of(invalidated));

        assertNull(assessmentService.resolveStartableAttempt(
                invalidated.getAssessment().getAssessmentId(), invalidated.getStudent().getUserId(), null));
    }

    @Test
    void inProgressAttemptRemainsStartable() {
        AssessmentAttempt inProgress = attempt(16, AssessmentAttempt.AttemptStatus.IN_PROGRESS);
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                inProgress.getAssessment().getAssessmentId(), inProgress.getStudent().getUserId()))
                .thenReturn(Optional.of(inProgress));

        assertSame(inProgress, assessmentService.resolveStartableAttempt(
                inProgress.getAssessment().getAssessmentId(), inProgress.getStudent().getUserId(), null));
    }

    // ─── bindAttemptAtStart (fresh-attempt creation) ──────────────

    @Test
    void bindStartCreatesFreshAttemptAfterDisclaimedPriorOnReopenedSlot() {
        Assessment assessment = assessment(301L);
        User student = student(5);
        AssessmentSlot slot = AssessmentSlot.builder()
                .slotId(41L)
                .assessment(assessment)
                .student(student)
                .status(AssessmentSlot.SlotStatus.BOOKED)
                .build();
        AssessmentAttempt prior = attempt(17, AssessmentAttempt.AttemptStatus.INVALIDATED);
        prior.setSlot(slot);

        // The prior INVALIDATED attempt is the slot's latest → resolve returns null
        // and createAttemptForBooking chains it as parent.
        when(attemptRepository.findTopBySlot_SlotIdOrderByAttemptNumberDesc(slot.getSlotId()))
                .thenReturn(Optional.of(prior));
        when(attemptRepository.countByAssessment_AssessmentIdAndStudent_UserId(301L, 5)).thenReturn(1L);
        when(attemptRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(slotRepository.findById(slot.getSlotId())).thenReturn(Optional.of(slot));
        when(userRepository.findById(5)).thenReturn(Optional.of(student));
        when(assessmentRepository.findById(301L)).thenReturn(Optional.of(assessment));

        AssessmentAttempt bound = assessmentService.bindAttemptAtStart(301L, 5, slot.getSlotId(), "dv-test");

        assertNotNull(bound);
        assertEquals(AssessmentAttempt.AttemptStatus.ELIGIBLE, bound.getStatus());
        assertEquals(Integer.valueOf(2), bound.getAttemptNumber());
        assertEquals("dv-test", bound.getDeviceHash());
        assertSame(prior, bound.getParentAttempt());
        assertNotNull(bound.getStartedAt());
    }

    @Test
    void bindStartRefusesPreStartAttemptOnSweptSlot() {
        Assessment assessment = assessment(302L);
        User student = student(6);
        AssessmentSlot expired = AssessmentSlot.builder()
                .slotId(42L)
                .assessment(assessment)
                .student(student)
                .status(AssessmentSlot.SlotStatus.EXPIRED)
                .build();
        AssessmentAttempt preStart = attempt(18, AssessmentAttempt.AttemptStatus.CREATED);
        preStart.setSlot(expired);

        when(attemptRepository.findTopBySlot_SlotIdOrderByAttemptNumberDesc(expired.getSlotId()))
                .thenReturn(Optional.of(preStart));

        // The slot has been swept (EXPIRED no-show): the pre-start attempt can no
        // longer be bound, even though its status is still CREATED.
        assertNull(assessmentService.bindAttemptAtStart(302L, 6, expired.getSlotId(), "dv-test"));
    }

    // ─── helpers ──────────────────────────────────────────────────

    private static Assessment assessment(Long assessmentId) {
        return Assessment.builder().assessmentId(assessmentId).build();
    }

    private static User student(Integer userId) {
        return User.builder().userId(userId).build();
    }

    private static AssessmentAttempt attempt(long attemptId, AssessmentAttempt.AttemptStatus status) {
        return AssessmentAttempt.builder()
                .attemptId(attemptId)
                .assessment(assessment(301L))
                .student(student(5))
                .attemptNumber((int) attemptId)
                .status(status)
                .build();
    }
}