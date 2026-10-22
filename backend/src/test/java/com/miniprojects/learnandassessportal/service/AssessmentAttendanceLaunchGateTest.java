package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.server.ResponseStatusException;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The instructor-marked attendance gate, pinned where it actually lives: the single
 * {@code enforceSlotTimeOrProctoring} choke point in {@link AssessmentService}.
 *
 * <p>Four things are load-bearing and each is invisible from a happy-path E2E run:</p>
 * <ol>
 *   <li><b>Booking before attendance.</b> With no active booking the student must get the
 *       booking message; consulting attendance first would report "wait to be marked
 *       Present" for a seat the student never booked.</li>
 *   <li><b>Attendance before the clock.</b> An ABSENT student whose slot window has not
 *       even opened must get the attendance message, not the clock message. The mark is
 *       the thing they are actually waiting on, and a clock message is un-actionable
 *       (it would imply they should wait for a time that has not arrived while the real
 *       blocker is an instructor who has not called their name yet).</li>
 *   <li><b>Fail closed.</b> requirePresent=true blocks an ABSENT seat.</li>
 *   <li><b>Finish/submit is exempt.</b> Attendance gates LAUNCH, not completion. A student
 *       who was PRESENT when they started must still be able to submit even if the
 *       instructor flips them back to ABSENT mid-exam — otherwise they lose an attempt
 *       they were entitled to and cannot get it back.</li>
 * </ol>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentAttendanceLaunchGateTest {

    private static final Long ASSESSMENT_ID = 6098L;
    private static final Integer STUDENT = 7211;
    private static final String ATTENDANCE_MSG_FRAGMENT = "has not marked you Present";

    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentAttendanceService assessmentAttendanceService;

    @InjectMocks private AssessmentService service;

    private Assessment assessment() {
        return Assessment.builder().assessmentId(ASSESSMENT_ID).title("Java Assessment").build();
    }

    /** A booking whose slot window is currently OPEN and still running. */
    private StudentBooking openWindowBooking() {
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        BookingSlot slot = BookingSlot.builder()
                .slotId(9106L)
                .startDateTime(now.minusMinutes(10))
                .endDateTime(now.plusMinutes(50))
                .durationMinutes(60)
                .build();
        return StudentBooking.builder()
                .bookingId(9103L)
                .slot(slot)
                .build();
    }

    /** A booking whose slot window has NOT opened yet — so the clock would reject. */
    private StudentBooking futureWindowBooking() {
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        BookingSlot slot = BookingSlot.builder()
                .slotId(9106L)
                .startDateTime(now.plusHours(2))
                .endDateTime(now.plusHours(3))
                .durationMinutes(60)
                .build();
        return StudentBooking.builder()
                .bookingId(9103L)
                .slot(slot)
                .build();
    }

    private void invoke(Assessment a, Integer userId, long graceSeconds, boolean requirePresent) throws Exception {
        Method m = AssessmentService.class.getDeclaredMethod(
                "enforceSlotTimeOrProctoring", Assessment.class, Integer.class, long.class, boolean.class);
        m.setAccessible(true);
        m.invoke(service, a, userId, graceSeconds, requirePresent);
    }

    /** Runs the gate and returns the message the student would actually be shown. */
    private static String messageOf(ThrowingRunnable e) {
        try {
            e.run();
        } catch (Throwable thrown) {
            for (Throwable t = thrown; t != null; t = t.getCause()) {
                if (t instanceof ResponseStatusException rse) return String.valueOf(rse.getReason());
            }
            throw new AssertionError("expected a ResponseStatusException but got: " + thrown, thrown);
        }
        throw new AssertionError("expected the gate to reject, but it let the student through");
    }

    /** Runs the gate and fails if anything is thrown, surfacing the real cause. */
    private static void expectNoThrow(ThrowingRunnable e) {
        try {
            e.run();
        } catch (Throwable thrown) {
            for (Throwable t = thrown; t != null; t = t.getCause()) {
                if (t instanceof ResponseStatusException rse) {
                    throw new AssertionError("expected the gate to pass but it rejected: "
                            + rse.getReason(), thrown);
                }
            }
            throw new AssertionError("expected the gate to pass but it threw: " + thrown, thrown);
        }
    }

    private interface ThrowingRunnable { void run() throws Throwable; }

    // ─── 1. booking is checked before attendance ───────────────────────────────

    /**
     * No active booking => booking message, and attendance is never even asked. A student
     * who has not booked must not be told to wait for an instructor to mark a seat that
     * does not exist for them.
     */
    @Test
    void noActiveBookingFailsOnBookingAndNeverConsultsAttendance() {
        when(studentBookingRepository.findActiveBooking(STUDENT, ASSESSMENT_ID)).thenReturn(List.of());

        String msg = messageOf(() -> invoke(assessment(), STUDENT, 0L, true));

        assertTrue(msg.contains("No active booking"), "expected the booking message, got: " + msg);
        verify(assessmentAttendanceService, never()).assertPresentForLaunch(any(StudentBooking.class));
    }

    /** A booking whose slot row is missing is also a booking failure, not an attendance one. */
    @Test
    void bookingWithoutASlotFailsOnBooking() {
        StudentBooking slotless = StudentBooking.builder()
                .bookingId(9103L).slot(null).build();
        when(studentBookingRepository.findActiveBooking(STUDENT, ASSESSMENT_ID)).thenReturn(List.of(slotless));

        String msg = messageOf(() -> invoke(assessment(), STUDENT, 0L, true));

        assertTrue(msg.contains("No active booking"), "expected the booking message, got: " + msg);
        verify(assessmentAttendanceService, never()).assertPresentForLaunch(any(StudentBooking.class));
    }

    // ─── 2. attendance is checked before the clock ─────────────────────────────

    /**
     * The ordering invariant. The slot window has not opened AND the seat is ABSENT. The
     * clock check would say "you can only start after <future time>". That message is
     * strictly worse: the student would sit there waiting on a clock for a window that
     * will still be closed when it arrives, because the real blocker is the instructor.
     */
    @Test
    void absentSeatBeatsAFutureSlotWindowInTheMessageTheStudentSees() {
        when(studentBookingRepository.findActiveBooking(STUDENT, ASSESSMENT_ID))
                .thenReturn(List.of(futureWindowBooking()));
        org.mockito.Mockito.doThrow(new ResponseStatusException(
                org.springframework.http.HttpStatus.FORBIDDEN,
                "Attendance pending. Your instructor has not marked you Present for this slot yet. "
                        + "Please wait at your venue until you are marked Present."))
                .when(assessmentAttendanceService).assertPresentForLaunch(any(StudentBooking.class));

        String msg = messageOf(() -> invoke(assessment(), STUDENT, 0L, true));

        assertTrue(msg.contains(ATTENDANCE_MSG_FRAGMENT),
                "an ABSENT student must be told to wait for the instructor, not for a clock that "
                        + "would still be closed when it opens. Got: " + msg);
        assertTrue(!msg.contains("booking window opens"),
                "the clock message must not leak in front of the attendance message. Got: " + msg);
    }

    /** With PRESENT and a still-future window, the clock IS the blocker — so the ordering
     *  did not simply suppress the window check. */
    @Test
    void presentSeatWithAFutureWindowStillGetsTheClockMessage() {
        when(studentBookingRepository.findActiveBooking(STUDENT, ASSESSMENT_ID))
                .thenReturn(List.of(futureWindowBooking()));

        String msg = messageOf(() -> invoke(assessment(), STUDENT, 0L, true));

        assertTrue(msg.contains("booking window opens"),
                "once attendance is satisfied the window check must still apply. Got: " + msg);
        verify(assessmentAttendanceService).assertPresentForLaunch(any(StudentBooking.class));
    }

    // ─── 3. fail closed on the launch paths ────────────────────────────────────

    /** The gate delegates to the attendance service, which throws for ABSENT; that
     *  403 must reach the caller untouched. */
    @Test
    void absentSeatBlocksLaunchWithTheAttendanceMessage() {
        when(studentBookingRepository.findActiveBooking(STUDENT, ASSESSMENT_ID))
                .thenReturn(List.of(openWindowBooking()));
        org.mockito.Mockito.doThrow(new ResponseStatusException(
                org.springframework.http.HttpStatus.FORBIDDEN,
                "Attendance pending. Your instructor has not marked you Present for this slot yet. "
                        + "Please wait at your venue until you are marked Present."))
                .when(assessmentAttendanceService).assertPresentForLaunch(any(StudentBooking.class));

        String msg = messageOf(() -> invoke(assessment(), STUDENT, 0L, true));

        assertTrue(msg.contains(ATTENDANCE_MSG_FRAGMENT), "expected the attendance message, got: " + msg);
    }

    /** A PRESENT seat inside an open window passes the whole gate. */
    @Test
    void presentSeatInsideAnOpenWindowPassesTheGate() {
        when(studentBookingRepository.findActiveBooking(STUDENT, ASSESSMENT_ID))
                .thenReturn(List.of(openWindowBooking()));
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                anyLong(), anyInt())).thenReturn(Optional.empty());

        expectNoThrow(() -> invoke(assessment(), STUDENT, 0L, true));
        verify(assessmentAttendanceService).assertPresentForLaunch(any(StudentBooking.class));
    }

    // ─── 4. finish/submit is exempt ────────────────────────────────────────────

    /**
     * Attendance gates LAUNCH, not completion. On the finish/submit path
     * (requirePresent=false) attendance must NOT be consulted at all — so a student
     * marked PRESENT when they launched can always submit, even if the instructor flips
     * them back to ABSENT while they are still writing.
     */
    @Test
    void finishAndSubmitDoNotRecheckAttendance() {
        when(studentBookingRepository.findActiveBooking(STUDENT, ASSESSMENT_ID))
                .thenReturn(List.of(openWindowBooking()));
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                anyLong(), anyInt())).thenReturn(Optional.empty());

        // A student who launched while PRESENT must not lose their submission just because
        // the roll-call changed mid-exam.
        expectNoThrow(() -> invoke(assessment(), STUDENT, 0L, false));

        verify(assessmentAttendanceService, never()).assertPresentForLaunch(any(StudentBooking.class));
    }

    /**
     * The exemption must not become a blanket pass: the booking and window checks still
     * run on the finish path. A finished attempt with no active booking is still a 403.
     */
    @Test
    void finishPathStillEnforcesBooking() {
        when(studentBookingRepository.findActiveBooking(STUDENT, ASSESSMENT_ID)).thenReturn(List.of());

        String msg = messageOf(() -> invoke(assessment(), STUDENT, 0L, false));

        assertTrue(msg.contains("No active booking"), "expected the booking message, got: " + msg);
    }

    /** And the window check still applies on finish, so a lapsed clock is not waivable. */
    @Test
    void finishPathStillEnforcesTheSlotWindow() {
        when(studentBookingRepository.findActiveBooking(STUDENT, ASSESSMENT_ID))
                .thenReturn(List.of(futureWindowBooking()));

        String msg = messageOf(() -> invoke(assessment(), STUDENT, 0L, false));

        assertTrue(msg.contains("booking window opens"),
                "the finish path must still respect the booking window. Got: " + msg);
    }

    // ─── the deadline still comes from the attempt's extension ────────────────

    /**
     * An extended deadline on the live attempt must be honoured by the window check, and
     * the attendance gate must not interfere with resolving it.
     */
    @Test
    void extendedAttemptDeadlineIsHonouredPastTheGate() {
        AssessmentAttempt extended = AssessmentAttempt.builder()
                .attemptId(9202L)
                .status(AssessmentAttempt.AttemptStatus.IN_PROGRESS)
                .effectiveDeadlineAt(AssessmentSlotTimeUtil.nowDateTime().plusMinutes(90))
                .build();
        when(studentBookingRepository.findActiveBooking(STUDENT, ASSESSMENT_ID))
                .thenReturn(List.of(openWindowBooking()));
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                eq(ASSESSMENT_ID), eq(STUDENT))).thenReturn(Optional.of(extended));

        // slot end is +50min but the extension pushes the effective deadline to +90min,
        // so this must NOT be rejected as "time is up".
        expectNoThrow(() -> invoke(assessment(), STUDENT, 0L, true));
    }
}