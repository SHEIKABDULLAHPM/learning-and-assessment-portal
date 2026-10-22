package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttendance;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttendanceRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import com.miniprojects.learnandassessportal.dto.MarkAttendanceRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ATTENDANCE is the single source of truth for assessment eligibility.
 *
 * <p>The separate instructor approval of a proctoring session was removed. These
 * tests pin the resulting contract:
 *
 * <ul>
 *   <li><b>present</b> — the mark alone makes the student launchable; nothing
 *       else has to be approved,</li>
 *   <li><b>absent</b> — the mark alone blocks the launch,</li>
 *   <li><b>correction</b> — flipping ABSENT back to PRESENT restores
 *       launchability (the session is never rewritten, so there is nothing left
 *       in a rejected state),</li>
 *   <li><b>expired</b> — an expired/absent booking is refused before the
 *       attendance gate is even consulted,</li>
 *   <li><b>no side effects</b> — marking attendance never creates or mutates a
 *       proctoring session.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AttendanceSingleSourceOfTruthTest {

    private static final Long ASSESSMENT_ID = 6098L;
    private static final Integer STUDENT_ID = 46;
    private static final Long BOOKING_ID = 77L;
    private static final String STUDENT_EMAIL = "student@example.com";
    private static final String INSTRUCTOR_EMAIL = "owner@example.com";

    @Mock private AssessmentAttendanceRepository attendanceRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private ProctoringSessionRepository proctoringSessionRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;
    @Mock private BookingNoticeService bookingNoticeService;

    @InjectMocks private AssessmentAttendanceService service;

    private User instructor;
    private User student;
    private Assessment assessment;
    private StudentBooking booking;
    private final AtomicReference<AssessmentAttendance> attendanceRow = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        instructor = User.builder().userId(2).email(INSTRUCTOR_EMAIL).fullName("Owner")
                .role(User.Role.INSTRUCTOR).build();
        student = User.builder().userId(STUDENT_ID).email(STUDENT_EMAIL).fullName("Sita")
                .role(User.Role.STUDENT).build();
        assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Final")
                .instructor(instructor).build();

        // The slot must be INSIDE the roll-call window (it opens 15 minutes before
        // the slot starts) for the seat to be markable at all.
        BookingSlot slot = BookingSlot.builder().slotId(31L)
                .startDateTime(java.time.LocalDateTime.now().plusMinutes(5))
                .endDateTime(java.time.LocalDateTime.now().plusMinutes(65))
                .build();
        booking = StudentBooking.builder().bookingId(BOOKING_ID).assessment(assessment)
                .student(student).slot(slot).status(StudentBooking.BookingStatus.BOOKED)
                .allocatedVenueName("Lab Block-2").build();

        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        when(attendanceRepository.findByAssessmentId(ASSESSMENT_ID)).thenReturn(List.of());
        when(userRepository.findByEmail(STUDENT_EMAIL)).thenReturn(Optional.of(student));
        when(userRepository.findByEmail(INSTRUCTOR_EMAIL)).thenReturn(Optional.of(instructor));
        when(studentBookingRepository.findByIdForUpdate(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(studentBookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        // The attendance row is a real stateful fixture: the save stub stores it and
        // the find stubs read it back, exactly as the database would.
        when(attendanceRepository.save(any(AssessmentAttendance.class)))
                .thenAnswer(inv -> {
                    AssessmentAttendance saved = inv.getArgument(0);
                    attendanceRow.set(saved);
                    return saved;
                });
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID))
                .thenAnswer(inv -> Optional.ofNullable(attendanceRow.get()));
        when(attendanceRepository.findByBookingIdForUpdate(BOOKING_ID))
                .thenAnswer(inv -> Optional.ofNullable(attendanceRow.get()));
        when(studentBookingRepository.findActiveBookingsForAssessment(any(), any()))
                .thenReturn(List.of(booking));
        when(proctoringSessionRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByStartedAtDesc(
                        ASSESSMENT_ID, STUDENT_ID))
                .thenReturn(Optional.empty());
    }

    private MarkAttendanceRequest mark(String status) {
        return MarkAttendanceRequest.builder()
                .entries(List.of(MarkAttendanceRequest.Entry.builder()
                        .bookingId(BOOKING_ID).status(status).build()))
                .build();
    }

    // ── present ─────────────────────────────────────────────────────────────

    @Test
    void aPresentMarkMakesTheStudentLaunchable() {
        service.markAttendance(ASSESSMENT_ID, mark("PRESENT"), INSTRUCTOR_EMAIL);

        // The launch gate reads the attendance row and now passes.
        service.assertPresentForLaunch(booking);
    }

    @Test
    void aPresentMarkNeverCreatesOrTouchesAProctoringSession() {
        service.markAttendance(ASSESSMENT_ID, mark("PRESENT"), INSTRUCTOR_EMAIL);

        verify(proctoringSessionRepository, never()).save(any(ProctoringSession.class));
    }

    // ── absent ──────────────────────────────────────────────────────────────

    @Test
    void anAbsentMarkBlocksTheLaunch() {
        service.markAttendance(ASSESSMENT_ID, mark("ABSENT"), INSTRUCTOR_EMAIL);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.assertPresentForLaunch(booking));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        assertTrue(ex.getReason().contains("marked Present"), ex.getReason());
    }

    @Test
    void anAbsentMarkNeverTouchesAProctoringSession() {
        service.markAttendance(ASSESSMENT_ID, mark("ABSENT"), INSTRUCTOR_EMAIL);

        verify(proctoringSessionRepository, never()).save(any(ProctoringSession.class));
    }

    // ── correction (the PRESENT <-> ABSENT pendulum) ────────────────────────

    @Test
    void flippingAbsentBackToPresentRestoresLaunchability() {
        // ABSENT first: the seat is refused ...
        service.markAttendance(ASSESSMENT_ID, mark("ABSENT"), INSTRUCTOR_EMAIL);
        assertThrows(ResponseStatusException.class, () -> service.assertPresentForLaunch(booking));

        // ... then the instructor corrects it. Nothing about the student's session
        // was rewritten, so there is no stale "rejected" state to recover from —
        // the attendance row simply becomes PRESENT again.
        attendanceRow.set(attendanceWith(AssessmentAttendance.Status.ABSENT));
        service.markAttendance(ASSESSMENT_ID, mark("PRESENT"), INSTRUCTOR_EMAIL);

        service.assertPresentForLaunch(booking);
        verify(proctoringSessionRepository, never()).save(any(ProctoringSession.class));
    }

    // ── expired / no booking ────────────────────────────────────────────────

    @Test
    void anExpiredBookingIsRefusedBeforeTheAttendanceGate() {
        booking.setStatus(StudentBooking.BookingStatus.EXPIRED);
        when(studentBookingRepository.findActiveBooking(STUDENT_ID, ASSESSMENT_ID)).thenReturn(List.of());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.assertPresentForLaunch(ASSESSMENT_ID, STUDENT_ID));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        assertTrue(ex.getReason().contains("No active booking"), ex.getReason());
    }

    @Test
    void aNeverMarkedSeatIsRefused() {
        // No attendance row at all: the gate fails CLOSED.
        attendanceRow.set(null);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.assertPresentForLaunch(booking));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    // ── helpers ─────────────────────────────────────────────────────────────

    private AssessmentAttendance attendanceWith(AssessmentAttendance.Status status) {
        return AssessmentAttendance.builder()
                .attendanceId(9L)
                .booking(booking).assessment(assessment).student(student)
                .status(status)
                .markedBy(instructor)
                .markedAt(java.time.LocalDateTime.now())
                .build();
    }
}
