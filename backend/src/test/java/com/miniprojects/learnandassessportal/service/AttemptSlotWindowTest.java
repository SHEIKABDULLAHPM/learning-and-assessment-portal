package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentResult;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.CourseLevel;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.CourseLevelRepository;
import com.miniprojects.learnandassessportal.repository.LevelProgressRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Regression tests for the attempt-scoped historical exam window and the
 * settings-driven code-review eligibility.
 *
 * <p>Background: {@code student_bookings} and {@code booking_slots} are transient — the
 * V065 retention sweep deletes expired slots together with their bookings, and
 * assessment/course delete cascades remove the rest. {@code assessment_attempts} is the
 * only permanent record of a student's exam, so the report timeline and the
 * booked-students view must read the window from the attempt (V066 {@code slot_start_at}
 * + {@code deadline_at}) and must never depend on a booking row that may already be
 * gone, nor on whichever booking happens to still exist.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AttemptSlotWindowTest {

    private static final Long ASSESSMENT_ID = 6101L;
    private static final Integer STUDENT_ID = 5266;
    private static final String STUDENT_EMAIL = "student@example.com";
    private static final LocalDateTime WINDOW_START = LocalDateTime.of(2026, 9, 30, 14, 0);
    private static final LocalDateTime WINDOW_END = LocalDateTime.of(2026, 9, 30, 15, 0);

    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private AssessmentResultRepository resultRepository;
    @Mock private UserRepository userRepository;
    @Mock private CourseEnrollmentRepository courseEnrollmentRepository;
    @Mock private CourseLevelRepository courseLevelRepository;
    @Mock private LevelProgressRepository levelProgressRepository;

    @InjectMocks private AssessmentService assessmentService;

    // ─── attempt-scoped window ─────────────────────────────────────

    @Test
    void windowComesFromTheAttemptSnapshotWhenTheBookingIsGone() {
        Assessment assessment = assessment(60);
        AssessmentAttempt attempt = attempt(1)
                .slotStartAt(WINDOW_START)
                .deadlineAt(WINDOW_END)
                .build();
        // The retention sweep already removed every booking row.
        when(studentBookingRepository.findByStudent_UserIdAndAssessment_AssessmentIdOrderByBookedAtDesc(
                STUDENT_ID, ASSESSMENT_ID)).thenReturn(List.of());

        LocalDateTime[] window = assessmentService.resolveAttemptSlotWindow(assessment, attempt);

        assertEquals(WINDOW_START, window[0]);
        assertEquals(WINDOW_END, window[1]);
        // The snapshot is authoritative — the booking table is not even consulted.
        verify(studentBookingRepository, never())
                .findByStudent_UserIdAndAssessment_AssessmentIdOrderByBookedAtDesc(any(), any());
    }

    @Test
    void windowPrefersTheAttemptsOwnSnapshotOverANewerBookingOfTheSameStudent() {
        // A reattempt leaves an OLD attempt plus a NEWER booking behind. The old attempt's
        // report must show the old window — reading the newest booking first made a
        // reattempt's historical report display the wrong exam time.
        Assessment assessment = assessment(60);
        AssessmentAttempt oldAttempt = attempt(1)
                .slotStartAt(WINDOW_START)
                .deadlineAt(WINDOW_END)
                .build();
        when(studentBookingRepository.findByStudent_UserIdAndAssessment_AssessmentIdOrderByBookedAtDesc(
                STUDENT_ID, ASSESSMENT_ID))
                .thenReturn(List.of(booking(901L, WINDOW_END.plusHours(3), WINDOW_END.plusHours(4))));

        LocalDateTime[] window = assessmentService.resolveAttemptSlotWindow(assessment, oldAttempt);

        assertEquals(WINDOW_START, window[0]);
        assertEquals(WINDOW_END, window[1]);
    }

    @Test
    void legacyAttemptWithoutSnapshotUsesTheBookingClosestToThatAttempt() {
        // Pre-V066 attempt: no slot_start_at. Several bookings survive, so the one
        // closest in time to THIS attempt is the booking that produced it.
        LocalDateTime attemptBookedAt = WINDOW_START.minusDays(1).withHour(9).withMinute(0);
        Assessment assessment = assessment(60);
        AssessmentAttempt legacy = attempt(1).bookedAt(attemptBookedAt).build();

        StudentBooking muchLater = booking(903L, WINDOW_START.plusDays(4), WINDOW_START.plusDays(4).plusHours(1));
        muchLater.setBookedAt(WINDOW_START.plusDays(1));
        StudentBooking theRealOne = booking(902L, WINDOW_START, WINDOW_END);
        theRealOne.setBookedAt(WINDOW_START.minusDays(1).withHour(9).withMinute(1));
        StudentBooking muchEarlier = booking(901L, WINDOW_START.minusDays(3), WINDOW_START.minusDays(3).plusHours(1));
        muchEarlier.setBookedAt(WINDOW_START.minusDays(5));

        when(studentBookingRepository.findByStudent_UserIdAndAssessment_AssessmentIdOrderByBookedAtDesc(
                STUDENT_ID, ASSESSMENT_ID)).thenReturn(List.of(muchLater, theRealOne, muchEarlier));

        LocalDateTime[] window = assessmentService.resolveAttemptSlotWindow(assessment, legacy);

        assertEquals(WINDOW_START, window[0]);
        assertEquals(WINDOW_END, window[1]);
    }

    @Test
    void legacyAttemptWithNoBookingDerivesTheStartFromTheDeadline() {
        // Booking already purged AND no V066 snapshot. The deadline IS the slot end, so
        // the start is recoverable as end - duration. The report must not fall back to the
        // assessment's generic scheduled_at, which is a completely different date.
        Assessment assessment = assessment(90);
        assessment.setScheduledAt(LocalDateTime.of(2026, 1, 1, 9, 0));
        AssessmentAttempt legacy = attempt(1).deadlineAt(WINDOW_END).build();
        when(studentBookingRepository.findByStudent_UserIdAndAssessment_AssessmentIdOrderByBookedAtDesc(
                STUDENT_ID, ASSESSMENT_ID)).thenReturn(List.of());

        LocalDateTime[] window = assessmentService.resolveAttemptSlotWindow(assessment, legacy);

        assertEquals(WINDOW_END.minusMinutes(90), window[0]);
        assertEquals(WINDOW_END, window[1]);
    }

    @Test
    void windowFallsBackToScheduledAtOnlyWhenTheAttemptKnowsNothing() {
        Assessment assessment = assessment(60);
        assessment.setScheduledAt(LocalDateTime.of(2026, 1, 1, 9, 0));

        LocalDateTime[] window = assessmentService.resolveAttemptSlotWindow(assessment, null);

        assertEquals(LocalDateTime.of(2026, 1, 1, 9, 0), window[0]);
        assertEquals(LocalDateTime.of(2026, 1, 1, 10, 0), window[1]);
    }

    @Test
    void nothingKnownYieldsNoWindowRatherThanAGuess() {
        LocalDateTime[] window = assessmentService.resolveAttemptSlotWindow(assessment(60), null);

        assertNull(window[0]);
        assertNull(window[1]);
    }

    // ─── settings-driven review eligibility ────────────────────────

    @Test
    void autoGradedResultBelowTheAssessmentPassMarkCannotRequestAReview() {
        // passMarks 60, scored 59.5 -> failed on the report, so reviewing that score
        // would be meaningless.
        Assessment assessment = assessment(60);
        assessment.setPassMarks(60);
        assessment.setResultVisibility(Assessment.ResultVisibility.IMMEDIATE);
        AssessmentResult result = result(assessment, 59.5, Boolean.FALSE).build();
        when(resultRepository.findById(900L)).thenReturn(Optional.of(result));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> assessmentService.submitCodeReviewRequest(900L, STUDENT_EMAIL, "please"));
        assertTrue(ex.getMessage().contains("pass mark"), ex.getMessage());
        verify(resultRepository, never()).save(any());
    }

    @Test
    void levelPassMarkDoesNotOverrideTheAssessmentThreshold() {
        // course_levels.pass_marks is the LEVEL's own configuration and is not used to
        // grade this assessment, so it must not decide review eligibility either.
        Assessment assessment = assessment(60);
        assessment.setPassMarks(100);
        assessment.setResultVisibility(Assessment.ResultVisibility.IMMEDIATE);
        assessment.setLevel(CourseLevel.builder().levelId(1L).passMarks(50).build());
        AssessmentResult result = result(assessment, 75.0, Boolean.FALSE).build();
        when(resultRepository.findById(901L)).thenReturn(Optional.of(result));

        assertThrows(ResponseStatusException.class,
                () -> assessmentService.submitCodeReviewRequest(901L, STUDENT_EMAIL, "please"));
    }

    @Test
    void aPassingResultIsReviewEligibleAndTheStoredFlagIsRepaired() {
        // The stored flag is a cache written at finish time. Requiring it as an AND would
        // permanently 403 a legitimate student whose instructor later LOWERED passMarks,
        // so the live decision wins and the flag is repaired on the way through.
        Assessment assessment = assessment(60);
        assessment.setPassMarks(60);
        assessment.setResultVisibility(Assessment.ResultVisibility.IMMEDIATE);
        AssessmentResult result = result(assessment, 82.0, Boolean.FALSE).build();
        when(resultRepository.findById(902L)).thenReturn(Optional.of(result));
        when(resultRepository.save(any(AssessmentResult.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        AssessmentResult saved = assessmentService.submitCodeReviewRequest(
                902L, STUDENT_EMAIL, "please review question 2");

        assertEquals(Boolean.TRUE, saved.getCodeReviewEligible());
        assertEquals(AssessmentResult.ReviewStatus.REVIEW_REQUESTED, saved.getReviewStatus());
        assertEquals("please review question 2", saved.getStudentComment());
    }

    @Test
    void manuallyGradedResultIsAlwaysReviewEligible() {
        // Manual Correction is graded by an instructor decision rather than an auto-score,
        // so a review is meaningful for every student regardless of percentage.
        Assessment assessment = assessment(60);
        assessment.setPassMarks(100);
        assessment.setResultVisibility(Assessment.ResultVisibility.MANUAL);
        AssessmentResult result = result(assessment, 12.0, Boolean.FALSE).build();
        when(resultRepository.findById(903L)).thenReturn(Optional.of(result));
        when(resultRepository.save(any(AssessmentResult.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        AssessmentResult saved = assessmentService.submitCodeReviewRequest(
                903L, STUDENT_EMAIL, "question 1 looks wrong");

        assertEquals(AssessmentResult.ReviewStatus.REVIEW_REQUESTED, saved.getReviewStatus());
    }

    @Test
    void aStudentCannotRequestAReviewOnSomebodyElsesResult() {
        Assessment assessment = assessment(60);
        assessment.setPassMarks(60);
        assessment.setResultVisibility(Assessment.ResultVisibility.IMMEDIATE);
        AssessmentResult result = result(assessment, 99.0, Boolean.TRUE).build();
        when(resultRepository.findById(904L)).thenReturn(Optional.of(result));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> assessmentService.submitCodeReviewRequest(904L, "someone.else@example.com", "mine"));
        assertTrue(ex.getMessage().contains("your own result"), ex.getMessage());
    }

    // ─── report timeline anchor ────────────────────────────────────

    @Test
    void reportTimelineUsesTheGradedAttemptWhenAResultExists() {
        AssessmentAttempt graded = attempt(2).slotStartAt(WINDOW_START).deadlineAt(WINDOW_END).build();

        AssessmentAttempt anchor = assessmentService.resolveReportTimelineAttempt(ASSESSMENT_ID, STUDENT_ID, graded);

        assertSame(graded, anchor);
        // The graded attempt wins outright — the latest attempt must not be consulted.
        verify(attemptRepository, never())
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(any(), any());
    }

    @Test
    void reportTimelineFallsBackToTheLatestAttemptWhenNoResultExists() {
        // A student who booked/started but never finished still has a real window on
        // their attempt; the report must not degrade to assessment.scheduledAt.
        AssessmentAttempt latest = attempt(1)
                .slotStartAt(WINDOW_START)
                .deadlineAt(WINDOW_END)
                .build();
        when(attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(ASSESSMENT_ID, STUDENT_ID))
                .thenReturn(Optional.of(latest));

        AssessmentAttempt anchor = assessmentService.resolveReportTimelineAttempt(ASSESSMENT_ID, STUDENT_ID, null);

        assertSame(latest, anchor);
        LocalDateTime[] window = assessmentService.resolveAttemptSlotWindow(assessment(60), anchor);
        assertEquals(WINDOW_START, window[0]);
        assertEquals(WINDOW_END, window[1]);
    }

    @Test
    void reportTimelineIsNullWhenTheStudentNeverStarted() {
        when(attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(ASSESSMENT_ID, STUDENT_ID))
                .thenReturn(Optional.empty());

        assertNull(assessmentService.resolveReportTimelineAttempt(ASSESSMENT_ID, STUDENT_ID, null));
    }

    // ─── helpers ───────────────────────────────────────────────────

    private static Assessment assessment(int durationMinutes) {
        Course course = new Course();
        course.setCourseId(1);
        return Assessment.builder()
                .assessmentId(ASSESSMENT_ID)
                .course(course)
                .durationMinutes(durationMinutes)
                .build();
    }

    private static User student() {
        return User.builder()
                .userId(STUDENT_ID)
                .email(STUDENT_EMAIL)
                .fullName("Test Student")
                .build();
    }

    private static AssessmentAttempt.AssessmentAttemptBuilder attempt(int number) {
        return AssessmentAttempt.builder()
                .attemptId((long) number)
                .assessment(assessment(60))
                .student(student())
                .attemptNumber(number)
                .attemptCycle(1)
                .status(AssessmentAttempt.AttemptStatus.COMPLETED);
    }

    private static StudentBooking booking(Long id, LocalDateTime start, LocalDateTime end) {
        return StudentBooking.builder()
                .bookingId(id)
                .assessment(assessment(60))
                .student(student())
                .slot(BookingSlot.builder()
                        .slotId(id)
                        .startDateTime(start)
                        .endDateTime(end)
                        .durationMinutes(60)
                        .build())
                .status(StudentBooking.BookingStatus.BOOKED)
                .build();
    }

    private static AssessmentResult.AssessmentResultBuilder result(
            Assessment assessment, Double percentage, Boolean codeReviewEligible) {
        return AssessmentResult.builder()
                .resultId(900L)
                .assessment(assessment)
                .student(student())
                .percentage(percentage)
                .totalScore(percentage)
                .maxScore(100.0)
                .codeReviewEligible(codeReviewEligible)
                .reviewStatus(AssessmentResult.ReviewStatus.PENDING)
                .published(true)
                .attemptNumber(1)
                .finalStatus(AssessmentResult.FinalStatus.CLEARED);
    }
}
