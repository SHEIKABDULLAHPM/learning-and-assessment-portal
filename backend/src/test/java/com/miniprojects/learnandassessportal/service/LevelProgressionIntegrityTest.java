package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.CourseEnrollment;
import com.miniprojects.learnandassessportal.model.CourseLevel;
import com.miniprojects.learnandassessportal.model.LevelProgress;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentResult;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.CourseLevelRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.LessonProgressRepository;
import com.miniprojects.learnandassessportal.repository.LevelProgressRepository;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptRepository;
import com.miniprojects.learnandassessportal.repository.QuizRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.StudentLevelStatusHistoryRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Regression tests for level-progression integrity: a level's outcome must never be
 * silently reverted.
 *
 * <p>Two defects are covered.</p>
 * <ul>
 *   <li>A late/duplicated FAILED result for a level that is already COMPLETED used to
 *       flip it back to IN_PROGRESS, wiping its place in the course and leaving a stale
 *       completion timestamp — the student could redo a level they had already passed.</li>
 *   <li>Passing a LEVEL-LINKED assessment used to mark the whole COURSE enrollment
 *       complete, so the course read as finished after the first level. Only the final
 *       level may complete the enrollment.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LevelProgressionIntegrityTest {

    private static final Integer STUDENT_ID = 5266;
    private static final Long LEVEL_ID = 11001L;

    @Mock private LevelProgressRepository levelProgressRepository;
    @Mock private CourseLevelRepository courseLevelRepository;
    @Mock private CourseEnrollmentRepository courseEnrollmentRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private StudentLevelStatusHistoryRepository statusHistoryRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private ModuleRepository moduleRepository;
    @Mock private LessonProgressRepository lessonProgressRepository;
    @Mock private QuizRepository quizRepository;
    @Mock private QuizAttemptRepository quizAttemptRepository;
    @Mock private UserRepository userRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentResultRepository assessmentResultRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository assessmentAttemptRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.AssessmentAttendanceRepository assessmentAttendanceRepository;
    @Mock private BookingNoticeService bookingNoticeService;

    @InjectMocks private LevelProgressionService levelProgressionService;

    @Test
    void aLateFailureDoesNotReopenAnAlreadyCompletedLevel() {
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.COMPLETED,
                LevelProgress.ProgressStatus.CLEARED, LevelProgress.AssessmentStatus.PASSED);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));
        when(courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(any(), any()))
                .thenReturn(true);
        when(levelProgressRepository.save(any(LevelProgress.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        LevelProgress result = levelProgressionService.evaluateLevelAssessment(STUDENT_ID, LEVEL_ID, false);

        // Untouched: still completed, and no compensating write at all.
        assertEquals(LevelProgress.LevelOverallStatus.COMPLETED, result.getLevelStatus());
        assertEquals(LevelProgress.ProgressStatus.CLEARED, result.getProgressStatus());
        assertEquals(LevelProgress.AssessmentStatus.PASSED, result.getAssessmentStatus());
        verify(levelProgressRepository, never()).save(any(LevelProgress.class));
        // The next level must not be re-unlocked / re-completed either.
        verify(courseLevelRepository, never())
                .findByCourse_CourseIdAndLevelNumber(any(), anyInt());
    }

    @Test
    void aFailureNeverUnblocksABlockedLevel() {
        // A BLOCKED level is rejected by the access check before any decision runs, so
        // the failure cannot even reach the progression writes.
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.BLOCKED, LevelProgress.AssessmentStatus.BOOKED);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));

        assertThrows(ResponseStatusException.class,
                () -> levelProgressionService.evaluateLevelAssessment(STUDENT_ID, LEVEL_ID, false));
        assertEquals(LevelProgress.ProgressStatus.BLOCKED, progress.getProgressStatus());
        verify(levelProgressRepository, never()).save(any(LevelProgress.class));
    }

    @Test
    void aFailureOnAnOpenLevelReopensItForTheNextCycle() {
        // The normal, intended behaviour must be preserved: an in-progress level with
        // attempts left goes back to ELIGIBLE so the student can re-book.
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.NOT_CLEARED, LevelProgress.AssessmentStatus.SUBMITTED);
        progress.setCurrentCycleAttemptCount(1);
        CourseLevel level = level(1, 3); // attemptLimit 3, course has a next level
        progress.setLevel(level);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));
        when(courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(any(), any()))
                .thenReturn(true);
        when(levelProgressRepository.save(any(LevelProgress.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        LevelProgress result = levelProgressionService.evaluateLevelAssessment(STUDENT_ID, LEVEL_ID, false);

        assertEquals(LevelProgress.AssessmentStatus.ELIGIBLE, result.getAssessmentStatus());
        assertEquals(LevelProgress.LevelOverallStatus.IN_PROGRESS, result.getLevelStatus());
    }

    @Test
    void clearingANonFinalLevelLeavesTheCourseEnrollmentOpen() {
        // Passing level 1 of 3 must NOT complete the course.
        Course course = new Course();
        course.setCourseId(1);
        CourseLevel level = level(1, 3);
        level.setCourse(course);
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.NOT_CLEARED, LevelProgress.AssessmentStatus.SUBMITTED);
        progress.setLevel(level);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));
        when(courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(any(), any()))
                .thenReturn(true);
        CourseLevel nextPublished = level(2, 3);
        nextPublished.setStatus(CourseLevel.LevelStatus.PUBLISHED);
        when(courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(1))
                .thenReturn(java.util.List.of(level, nextPublished));
        when(levelProgressRepository.save(any(LevelProgress.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        LevelProgress result = levelProgressionService.evaluateLevelAssessment(STUDENT_ID, LEVEL_ID, true);

        assertEquals(LevelProgress.LevelOverallStatus.COMPLETED, result.getLevelStatus());
        assertEquals(LevelProgress.AssessmentStatus.PASSED, result.getAssessmentStatus());
        verify(courseEnrollmentRepository, never())
                .findByCourse_CourseIdAndStudent_UserId(any(), any());
    }

    @Test
    void clearingTheFinalLevelCompletesTheCourseEnrollment() {
        Course course = new Course();
        course.setCourseId(1);
        CourseLevel level = level(3, 3); // final level — no level 4
        level.setCourse(course);
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.NOT_CLEARED, LevelProgress.AssessmentStatus.SUBMITTED);
        progress.setLevel(level);
        CourseEnrollment enrollment = new CourseEnrollment();
        enrollment.setCompleted(false);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));
        when(courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(any(), any()))
                .thenReturn(true);
        level.setStatus(CourseLevel.LevelStatus.PUBLISHED);
        when(courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(1))
                .thenReturn(java.util.List.of(level));
        when(courseEnrollmentRepository.findByCourse_CourseIdAndStudent_UserId(1, STUDENT_ID))
                .thenReturn(Optional.of(enrollment));
        when(levelProgressRepository.save(any(LevelProgress.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(courseEnrollmentRepository.save(any(CourseEnrollment.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        levelProgressionService.evaluateLevelAssessment(STUDENT_ID, LEVEL_ID, true);

        verify(courseEnrollmentRepository).save(any(CourseEnrollment.class));
    }

    @Test
    void reconcileNeverDowngradesASettledLevel() {
        // A BOOKED assessmentStatus on a completed level is contradictory data, but the
        // reconciliation read must not "fix" it by reopening the level.
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.COMPLETED,
                LevelProgress.ProgressStatus.CLEARED, LevelProgress.AssessmentStatus.BOOKED);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));

        LevelProgress result = levelProgressionService.reconcileBookedAssessmentStatus(STUDENT_ID, LEVEL_ID);

        assertEquals(LevelProgress.AssessmentStatus.BOOKED, result.getAssessmentStatus());
        assertEquals(LevelProgress.LevelOverallStatus.COMPLETED, result.getLevelStatus());
        verify(levelProgressRepository, never()).save(any(LevelProgress.class));
    }

    @Test
    void reconcileRestoresEligibleWhenAStaleBookingIsGone() {
        // The original purpose: a BOOKED status with no surviving booking leaves the
        // student stuck, so it must fall back to ELIGIBLE and allow a re-book.
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.NOT_CLEARED, LevelProgress.AssessmentStatus.BOOKED);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));
        when(studentBookingRepository.findActiveBookingsForLevel(any(), any(), any()))
                .thenReturn(java.util.List.of());
        when(levelProgressRepository.save(any(LevelProgress.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        LevelProgress result = levelProgressionService.reconcileBookedAssessmentStatus(STUDENT_ID, LEVEL_ID);

        assertEquals(LevelProgress.AssessmentStatus.ELIGIBLE, result.getAssessmentStatus());
        verify(levelProgressRepository).save(any(LevelProgress.class));
    }

    @Test
    void reconcileClearsAStaleBookedEvenWhenTheLevelIsCleared() {
        // A student who already CLEARED the level still books a re-attempt; when that
        // booking is cancelled/expired the seat is gone, so assessment_status must go
        // back to ELIGIBLE. Keeping BOOKED would fail isAssessmentEligible (ELIGIBLE /
        // BOOKING_REQUIRED only) and lock the cleared student out of re-booking forever.
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.CLEARED, LevelProgress.AssessmentStatus.BOOKED);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));
        when(studentBookingRepository.findActiveBookingsForLevel(any(), any(), any()))
                .thenReturn(java.util.List.of());
        when(levelProgressRepository.save(any(LevelProgress.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        LevelProgress result = levelProgressionService.reconcileBookedAssessmentStatus(STUDENT_ID, LEVEL_ID);

        assertEquals(LevelProgress.AssessmentStatus.ELIGIBLE, result.getAssessmentStatus());
        assertEquals(LevelProgress.ProgressStatus.CLEARED, result.getProgressStatus(),
                "the pass verdict itself must never be touched by a booking reconcile");
        verify(levelProgressRepository).save(any(LevelProgress.class));
    }

    @Test
    void reconcileReturnsNullWhenTheStudentHasNoProgressForTheLevel() {
        // A reconcile is a best-effort consistency pass. A student with no progress row
        // has nothing to reconcile, so it must return null instead of throwing -- a throw
        // here marks the caller's shared transaction rollback-only and turns a successful
        // booking cancel/expire into a 500.
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.empty());

        LevelProgress result = levelProgressionService.reconcileBookedAssessmentStatus(STUDENT_ID, LEVEL_ID);

        assertNull(result, "no progress row must yield null, not an exception");
        verify(levelProgressRepository, never()).save(any(LevelProgress.class));
        verify(studentBookingRepository, never()).findActiveBookingsForLevel(any(), any(), any());
    }

    // ─── helpers ───────────────────────────────────────────────────

    private void coolDownStubs(Assessment assessment) {
        when(assessmentRepository.findFirstByLevel_LevelIdOrderByCreatedAtDescAssessmentIdDesc(LEVEL_ID))
                .thenReturn(Optional.of(assessment));
        when(studentBookingRepository.findTopByStudent_UserIdAndAssessment_AssessmentIdOrderByBookedAtDesc(
                        any(), any())).thenReturn(Optional.empty());
        // Mirror BookingNoticeService's arithmetic — the resolver reads the helper so
        // the gate and the panel share one clock; the mock reproduces its semantics.
        when(bookingNoticeService.noticeEndsAt(any(), anyInt()))
                .thenAnswer(inv -> {
                    LocalDateTime ref = inv.getArgument(0, LocalDateTime.class);
                    Integer hours = inv.getArgument(1, Integer.class);
                    return ref == null ? null : ref.plusHours(hours);
                });
    }

    private static Assessment coolDownAssessment() {
        Assessment assessment = new Assessment();
        assessment.setAssessmentId(6098L);
        assessment.setPassMarks(50);
        return assessment;
    }

    private static AssessmentResult coolDownFailure(LocalDateTime completedAt) {
        AssessmentResult result = new AssessmentResult();
        result.setFinalStatus(AssessmentResult.FinalStatus.NOT_CLEARED);
        result.setPercentage(20.0);
        result.setCompletedAt(completedAt);
        return result;
    }

    @Test
    void cooldownHonoursAShortConfiguredNoticePeriod() {
        // Admin sets 6h: a failure 10h ago must NOT block booking. The old hardcoded
        // 24h rule would still report a cooldown here and contradict the panel, which
        // re-opens after the configured notice period.
        when(bookingNoticeService.noticeHours()).thenReturn(6);
        coolDownStubs(coolDownAssessment());
        when(assessmentResultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                        any(), any()))
                .thenReturn(Optional.of(coolDownFailure(AssessmentSlotTimeUtil.nowDateTime().minusHours(10))));

        assertFalse(levelProgressionService.isAssessmentCooldownActive(STUDENT_ID, LEVEL_ID));
    }

    @Test
    void cooldownHonoursALongConfiguredNoticePeriod() {
        // Admin sets 48h: a failure 30h ago must still block booking. The old
        // hardcoded 24h rule would have reopened booking while the panel still
        // shows the cooldown notice.
        when(bookingNoticeService.noticeHours()).thenReturn(48);
        coolDownStubs(coolDownAssessment());
        when(assessmentResultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                        any(), any()))
                .thenReturn(Optional.of(coolDownFailure(AssessmentSlotTimeUtil.nowDateTime().minusHours(30))));

        assertTrue(levelProgressionService.isAssessmentCooldownActive(STUDENT_ID, LEVEL_ID));
    }

    @Test
    void cooldownEndsExactlyWhenTheConfiguredNoticeExpires() {
        // Default 24h: a failure 25h ago is clear, one 23h ago still blocks — the same
        // instant the student panel flips, so gate and display agree.
        when(bookingNoticeService.noticeHours()).thenReturn(24);
        coolDownStubs(coolDownAssessment());
        when(assessmentResultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                        any(), any()))
                .thenReturn(Optional.of(coolDownFailure(AssessmentSlotTimeUtil.nowDateTime().minusHours(25))));
        assertFalse(levelProgressionService.isAssessmentCooldownActive(STUDENT_ID, LEVEL_ID));

        when(assessmentResultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                        any(), any()))
                .thenReturn(Optional.of(coolDownFailure(AssessmentSlotTimeUtil.nowDateTime().minusHours(23))));
        assertTrue(levelProgressionService.isAssessmentCooldownActive(STUDENT_ID, LEVEL_ID));
    }

    @Test
    void unattendedBookingCooldownHonoursTheConfiguredNoticePeriod() {
        // EXPIRED booking, slot ended 10h ago, never passed: 6h notice means clear.
        when(bookingNoticeService.noticeHours()).thenReturn(6);
        coolDownStubs(coolDownAssessment());
        when(assessmentResultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                        any(), any())).thenReturn(Optional.empty());
        StudentBooking booking = new StudentBooking();
        booking.setStatus(StudentBooking.BookingStatus.EXPIRED);
        booking.setUpdatedAt(AssessmentSlotTimeUtil.nowDateTime().minusHours(10));
        when(studentBookingRepository.findTopByStudent_UserIdAndAssessment_AssessmentIdOrderByBookedAtDesc(
                        any(), any())).thenReturn(Optional.of(booking));

        assertFalse(levelProgressionService.isAssessmentCooldownActive(STUDENT_ID, LEVEL_ID));
    }

    // ─── Cooldown misclassification regressions (§3) ───────────────

    @Test
    void aManualResultAwaitingAVerdictDoesNotStartTheFailedCooldown() {
        // MANUAL correction: the student submitted, finalStatus is PENDING and the
        // result is unpublished until the instructor decides. That is NOT a failure —
        // blocking rebooking now would punish a student for the instructor's queue.
        // (The old rule "finalStatus != CLEARED && percentage < passMarks" counted it.)
        when(bookingNoticeService.noticeHours()).thenReturn(24);
        coolDownStubs(coolDownAssessment());
        AssessmentResult pending = new AssessmentResult();
        pending.setFinalStatus(AssessmentResult.FinalStatus.PENDING);
        pending.setPublished(false);
        pending.setPercentage(10.0);
        pending.setCompletedAt(AssessmentSlotTimeUtil.nowDateTime().minusHours(1));
        when(assessmentResultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                        any(), any())).thenReturn(Optional.of(pending));

        assertFalse(levelProgressionService.isAssessmentCooldownActive(STUDENT_ID, LEVEL_ID));
    }

    @Test
    void aStaffCancelledBookingIsNotANoShowCooldown() {
        // CANCELLED is a staff-initiated seat release (the cancel flow's own comment
        // says "so they can re-book"). It is not the student missing a slot, so it
        // must never start the 24h clock. (The old rule counted CANCELLED and any
        // booking whose slot merely ended.)
        when(bookingNoticeService.noticeHours()).thenReturn(24);
        coolDownStubs(coolDownAssessment());
        when(assessmentResultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                        any(), any())).thenReturn(Optional.empty());
        StudentBooking booking = new StudentBooking();
        booking.setStatus(StudentBooking.BookingStatus.CANCELLED);
        booking.setUpdatedAt(AssessmentSlotTimeUtil.nowDateTime().minusHours(1));
        when(studentBookingRepository.findTopByStudent_UserIdAndAssessment_AssessmentIdOrderByBookedAtDesc(
                        any(), any())).thenReturn(Optional.of(booking));

        assertFalse(levelProgressionService.isAssessmentCooldownActive(STUDENT_ID, LEVEL_ID));
    }

    @Test
    void anExpiredBookingTheStudentAttendedIsNotANoShowCooldown() {
        // The seat was swept to EXPIRED, but the student was marked PRESENT (or
        // entered the exam) — attending and then having the booking expire is not a
        // no-show. (The old rule fired on EXPIRED regardless of attendance.)
        when(bookingNoticeService.noticeHours()).thenReturn(24);
        coolDownStubs(coolDownAssessment());
        when(assessmentResultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                        any(), any())).thenReturn(Optional.empty());
        StudentBooking booking = new StudentBooking();
        booking.setBookingId(777L);
        booking.setStatus(StudentBooking.BookingStatus.EXPIRED);
        booking.setUpdatedAt(AssessmentSlotTimeUtil.nowDateTime().minusHours(1));
        when(studentBookingRepository.findTopByStudent_UserIdAndAssessment_AssessmentIdOrderByBookedAtDesc(
                        any(), any())).thenReturn(Optional.of(booking));
        com.miniprojects.learnandassessportal.model.AssessmentAttendance attendance =
                new com.miniprojects.learnandassessportal.model.AssessmentAttendance();
        attendance.setStatus(com.miniprojects.learnandassessportal.model.AssessmentAttendance.Status.PRESENT);
        when(assessmentAttendanceRepository.findByBooking_BookingId(777L)).thenReturn(Optional.of(attendance));

        assertFalse(levelProgressionService.isAssessmentCooldownActive(STUDENT_ID, LEVEL_ID));
    }

    @Test
    void aGenuineNoShowInsideTheWindowStartsTheCooldown() {
        // The complement: EXPIRED, no PRESENT row, no started attempt, not passed —
        // the slot ended 1h ago and the 24h clock must be running.
        when(bookingNoticeService.noticeHours()).thenReturn(24);
        coolDownStubs(coolDownAssessment());
        when(assessmentResultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                        any(), any())).thenReturn(Optional.empty());
        StudentBooking booking = new StudentBooking();
        booking.setBookingId(888L);
        booking.setStatus(StudentBooking.BookingStatus.EXPIRED);
        booking.setUpdatedAt(AssessmentSlotTimeUtil.nowDateTime().minusHours(1));
        when(studentBookingRepository.findTopByStudent_UserIdAndAssessment_AssessmentIdOrderByBookedAtDesc(
                        any(), any())).thenReturn(Optional.of(booking));
        when(assessmentAttendanceRepository.findByBooking_BookingId(888L)).thenReturn(Optional.empty());
        when(assessmentAttemptRepository.countByBooking_BookingIdAndStatusIn(any(), any())).thenReturn(0L);

        assertTrue(levelProgressionService.isAssessmentCooldownActive(STUDENT_ID, LEVEL_ID));
    }

    // ─── Default per-cycle attempt limit of 5 (§2) ─────────────────

    @Test
    void effectiveAttemptLimitDefaultsToFiveWhenUnset() {
        assertEquals(5, levelProgressionService.effectiveAttemptLimit(level(1, null)));
        assertEquals(5, levelProgressionService.effectiveAttemptLimit(null));
        // A configured per-level value always overrides the default.
        assertEquals(3, levelProgressionService.effectiveAttemptLimit(level(1, 3)));
    }

    @Test
    void canBookRefusesOnceTheDefaultFiveIsSpent() {
        // No configured attempt_limit (the common case) must NOT mean "unlimited":
        // the business rule is five per cycle, then the learning restart.
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.NOT_CLEARED, LevelProgress.AssessmentStatus.ELIGIBLE);
        progress.setLevel(level(1, null));
        progress.setCurrentCycleAttemptCount(5);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));

        assertFalse(levelProgressionService.canBookAssessmentAttempt(STUDENT_ID, LEVEL_ID));

        progress.setCurrentCycleAttemptCount(4);
        assertTrue(levelProgressionService.canBookAssessmentAttempt(STUDENT_ID, LEVEL_ID));
    }

    @Test
    void reconcileRestartsLearningWhenTheCycleWasExhaustedWithoutAGradedAttempt() {
        // A no-show (or staff cancel) that consumed the LAST cycle seat never reaches
        // evaluateLevelAssessment, so nothing would ever reset the level — the student
        // would sit ELIGIBLE-but-unbookable forever. The reconcile must apply the same
        // learning restart the graded-fail path uses.
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.NOT_CLEARED, LevelProgress.AssessmentStatus.BOOKED);
        progress.setLevel(level(1, null)); // no configured limit -> default 5
        progress.setCurrentCycleAttemptCount(5);
        progress.setCurrentAttemptCycle(2);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));
        when(studentBookingRepository.findActiveBookingsForLevel(any(), any(), any()))
                .thenReturn(java.util.List.of());
        when(levelProgressRepository.save(any(LevelProgress.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findById(STUDENT_ID)).thenReturn(Optional.of(progress.getStudent()));
        when(statusHistoryRepository.save(any(
                com.miniprojects.learnandassessportal.model.StudentLevelStatusHistory.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        LevelProgress result = levelProgressionService.reconcileBookedAssessmentStatus(STUDENT_ID, LEVEL_ID);

        assertEquals(LevelProgress.AssessmentStatus.LOCKED, result.getAssessmentStatus());
        assertEquals(LevelProgress.LearningStatus.NOT_STARTED, result.getLearningStatus());
        assertEquals(Integer.valueOf(3), result.getCurrentAttemptCycle(), "cycle must advance 2 -> 3");
        assertEquals(Integer.valueOf(0), result.getCurrentCycleAttemptCount());
        verify(lessonProgressRepository)
                .deleteByStudent_UserIdAndLesson_Module_Level_LevelId(STUDENT_ID, LEVEL_ID);
        verify(statusHistoryRepository).save(any(
                com.miniprojects.learnandassessportal.model.StudentLevelStatusHistory.class));
    }

    // ─── Stranded exhausted-cycle self-heal (booking gate + reconcile) ─────────
    //
    // A cycle can be spent with NO graded fail ever running: bookings swept to EXPIRED
    // by a no-show, a staff-cancelled seat, or a TERMINATED attempt that never produced
    // a result. The graded-fail path (evaluateLevelAssessment) never fires, and the old
    // reconcile early-returned unless status was BOOKED — so a stranded student sat at
    // ELIGIBLE forever, refused by canBookAssessmentAttempt on every booking attempt
    // (live case: student 7211, level 11090, count 8, ELIGIBLE, no result rows).

    @Test
    void reconcileRestartsAnExhaustedCycleFromEligibleNotJustBooked() {
        // The exact stranded shape: ELIGIBLE (not BOOKED), cycle spent, no active
        // booking, no verdict in flight — the reconcile must heal it from any
        // non-settled status, not only the old BOOKED early-path.
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.NOT_CLEARED, LevelProgress.AssessmentStatus.ELIGIBLE);
        progress.setLevel(level(1, null)); // no configured limit -> default 5
        progress.setCurrentCycleAttemptCount(8);
        progress.setCurrentAttemptCycle(1);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));
        when(studentBookingRepository.findActiveBookingsForLevel(any(), any(), any()))
                .thenReturn(java.util.List.of());
        when(levelProgressRepository.save(any(LevelProgress.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findById(STUDENT_ID)).thenReturn(Optional.of(progress.getStudent()));
        when(statusHistoryRepository.save(any(
                com.miniprojects.learnandassessportal.model.StudentLevelStatusHistory.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        LevelProgress result = levelProgressionService.reconcileBookedAssessmentStatus(STUDENT_ID, LEVEL_ID);

        assertEquals(LevelProgress.AssessmentStatus.LOCKED, result.getAssessmentStatus());
        assertEquals(LevelProgress.LearningStatus.NOT_STARTED, result.getLearningStatus());
        assertEquals(Integer.valueOf(2), result.getCurrentAttemptCycle(), "cycle must advance 1 -> 2");
        assertEquals(Integer.valueOf(0), result.getCurrentCycleAttemptCount());
        verify(lessonProgressRepository)
                .deleteByStudent_UserIdAndLesson_Module_Level_LevelId(STUDENT_ID, LEVEL_ID);
    }

    @Test
    void reconcileNeverResetsWhileAManualVerdictIsPending() {
        // A MANUAL-correction result awaiting its verdict owns the reset decision
        // (evaluateLevelAssessment applies it when the verdict lands). Reconciling now
        // would race a second, premature learning restart — the level must be left
        // untouched, stale BOOKED or not.
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.NOT_CLEARED, LevelProgress.AssessmentStatus.BOOKED);
        progress.setLevel(level(1, null));
        progress.setCurrentCycleAttemptCount(8);
        progress.setCurrentAttemptCycle(1);
        progress.setLearningStatus(LevelProgress.LearningStatus.COMPLETED);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));
        when(studentBookingRepository.findActiveBookingsForLevel(any(), any(), any()))
                .thenReturn(java.util.List.of());
        when(assessmentResultRepository.existsByAssessment_Level_LevelIdAndStudent_UserIdAndFinalStatus(
                        any(), any(), any()))
                .thenReturn(true); // verdict still pending

        LevelProgress result = levelProgressionService.reconcileBookedAssessmentStatus(STUDENT_ID, LEVEL_ID);

        assertEquals(LevelProgress.AssessmentStatus.BOOKED, result.getAssessmentStatus(),
                "an in-flight verdict owns the reset — reconcile must not touch the level");
        assertEquals(Integer.valueOf(1), result.getCurrentAttemptCycle());
        assertEquals(Integer.valueOf(8), result.getCurrentCycleAttemptCount());
        assertEquals(LevelProgress.LearningStatus.COMPLETED, result.getLearningStatus(),
                "learning must be untouched while a verdict is pending");
        verify(lessonProgressRepository, never())
                .deleteByStudent_UserIdAndLesson_Module_Level_LevelId(any(), any());
    }

    @Test
    void reopenExhaustedCycleIfStuckResetsTheStrandedStudent() {
        // The booking-gate self-heal: stranded (ELIGIBLE, spent, no booking, no
        // verdict) → applies the same learning restart and reports true, so the gate
        // can answer with the truthful "redo learning and quiz" message.
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.NOT_CLEARED, LevelProgress.AssessmentStatus.ELIGIBLE);
        progress.setLevel(level(1, null)); // default 5
        progress.setCurrentCycleAttemptCount(8);
        progress.setCurrentAttemptCycle(1);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));
        when(studentBookingRepository.findActiveBookingsForLevel(any(), any(), any()))
                .thenReturn(java.util.List.of());
        when(levelProgressRepository.save(any(LevelProgress.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findById(STUDENT_ID)).thenReturn(Optional.of(progress.getStudent()));
        when(statusHistoryRepository.save(any(
                com.miniprojects.learnandassessportal.model.StudentLevelStatusHistory.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        assertTrue(levelProgressionService.reopenExhaustedCycleIfStuck(STUDENT_ID, LEVEL_ID));
        assertEquals(LevelProgress.AssessmentStatus.LOCKED, progress.getAssessmentStatus());
        assertEquals(LevelProgress.LearningStatus.NOT_STARTED, progress.getLearningStatus());
        assertEquals(Integer.valueOf(2), progress.getCurrentAttemptCycle());
        assertEquals(Integer.valueOf(0), progress.getCurrentCycleAttemptCount());
    }

    @Test
    void reopenExhaustedCycleIfStuckRefusesWhileAManualVerdictIsPending() {
        // Never race the verdict path: an unsettled MANUAL result means the student's
        // fate is still with the instructor, so no reset and no "reopened" answer.
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.NOT_CLEARED, LevelProgress.AssessmentStatus.ELIGIBLE);
        progress.setLevel(level(1, null));
        progress.setCurrentCycleAttemptCount(8);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));
        when(assessmentResultRepository.existsByAssessment_Level_LevelIdAndStudent_UserIdAndFinalStatus(
                        any(), any(), any()))
                .thenReturn(true);

        assertFalse(levelProgressionService.reopenExhaustedCycleIfStuck(STUDENT_ID, LEVEL_ID));
        assertEquals(Integer.valueOf(1), progress.getCurrentAttemptCycle());
        assertEquals(Integer.valueOf(8), progress.getCurrentCycleAttemptCount());
        verify(lessonProgressRepository, never())
                .deleteByStudent_UserIdAndLesson_Module_Level_LevelId(any(), any());
    }

    @Test
    void reopenExhaustedCycleIfStuckIgnoresSettledUnderLimitAndActiveBookingCases() {
        // Three shapes that must never self-heal:
        // (a) a settled (COMPLETED) level,
        // (b) a student still under the cap,
        // (c) a student with a real active booking.
        LevelProgress completed = progress(LevelProgress.LevelOverallStatus.COMPLETED,
                LevelProgress.ProgressStatus.CLEARED, LevelProgress.AssessmentStatus.PASSED);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(completed));
        assertFalse(levelProgressionService.reopenExhaustedCycleIfStuck(STUDENT_ID, LEVEL_ID),
                "a settled level must never be reset by the booking gate");

        LevelProgress underLimit = progress(LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.NOT_CLEARED, LevelProgress.AssessmentStatus.ELIGIBLE);
        underLimit.setLevel(level(1, 5));
        underLimit.setCurrentCycleAttemptCount(4);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(underLimit));
        assertFalse(levelProgressionService.reopenExhaustedCycleIfStuck(STUDENT_ID, LEVEL_ID),
                "an under-cap student is not stranded — the original refusal stands");

        LevelProgress withBooking = progress(LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.NOT_CLEARED, LevelProgress.AssessmentStatus.ELIGIBLE);
        withBooking.setLevel(level(1, null));
        withBooking.setCurrentCycleAttemptCount(8);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(withBooking));
        when(studentBookingRepository.findActiveBookingsForLevel(any(), any(), any()))
                .thenReturn(java.util.List.of(new StudentBooking()));
        assertFalse(levelProgressionService.reopenExhaustedCycleIfStuck(STUDENT_ID, LEVEL_ID),
                "an active booking means the student is mid-attempt — reconcile owns it");
    }

    private static CourseLevel level(int levelNumber, Integer attemptLimit) {
        return CourseLevel.builder()
                .levelId(LEVEL_ID)
                .levelNumber(levelNumber)
                .attemptLimit(attemptLimit)
                .build();
    }

    private static LevelProgress progress(
            LevelProgress.LevelOverallStatus levelStatus,
            LevelProgress.ProgressStatus progressStatus,
            LevelProgress.AssessmentStatus assessmentStatus) {
        Course course = new Course();
        course.setCourseId(1);
        CourseLevel level = level(1, 3);
        level.setCourse(course);
        return LevelProgress.builder()
                .level(level)
                .course(course)
                .student(com.miniprojects.learnandassessportal.model.User.builder()
                        .userId(STUDENT_ID).build())
                .levelStatus(levelStatus)
                .progressStatus(progressStatus)
                .assessmentStatus(assessmentStatus)
                .currentAttemptCycle(1)
                .currentCycleAttemptCount(0)
                .totalAttemptCount(0)
                .updatedAt(LocalDateTime.now())
                .build();
    }
}
