package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.InstructorAttendanceOverviewResponse;
import com.miniprojects.learnandassessportal.dto.MarkAttendanceRequest;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttendance;
import com.miniprojects.learnandassessportal.model.AssessmentResult;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import com.miniprojects.learnandassessportal.repository.AssessmentAttendanceRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * The Assessment Attendances roll call is a QUEUE of students still waiting to be
 * marked Present.
 *
 * <ul>
 *   <li>a student is <b>Absent by default</b> until the instructor explicitly
 *       marks them Present,</li>
 *   <li>marking them Present takes them off the list <b>immediately</b> and lets
 *       them proceed to proctoring setup,</li>
 *   <li>a seat whose slot has <b>ended</b> leaves the list too,</li>
 *   <li>neither can come back after a refresh, a navigation or a later API call,</li>
 *   <li>and the attendance ROW is history — removing a seat from the list never
 *       deletes it.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentAttendanceQueueTest {

    private static final Long ASSESSMENT_ID = 6098L;
    private static final Integer STUDENT_ID = 7211;
    private static final String INSTRUCTOR_EMAIL = "owner@example.com";
    private static final Long BOOKING_ID = 99956L;

    @Mock private AssessmentAttendanceRepository attendanceRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private ProctoringSessionRepository proctoringSessionRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;
    @Mock private BookingNoticeService bookingNoticeService;

    private AssessmentAttendanceService service;
    private Assessment assessment;
    private User student;
    private User instructor;
    private StudentBooking booking;
    private BookingSlot slot;

    @BeforeEach
    void setUp() {
        service = new AssessmentAttendanceService(
                attendanceRepository, studentBookingRepository, assessmentRepository,
                proctoringSessionRepository, userRepository, authorizationPolicyService,
                bookingNoticeService);

        instructor = User.builder().userId(2).email(INSTRUCTOR_EMAIL).fullName("Owner")
                .role(User.Role.INSTRUCTOR).build();
        student = User.builder().userId(STUDENT_ID).email("student@example.com").fullName("Sita")
                .role(User.Role.STUDENT).build();
        assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Final").build();

        // A slot that is running RIGHT NOW: it started 5 minutes ago and runs for
        // 60 more, so the roll call is open and the seat has not expired.
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        slot = BookingSlot.builder().slotId(9302L)
                .startDateTime(now.minusMinutes(5))
                .endDateTime(now.plusMinutes(60))
                .durationMinutes(65)
                .build();

        booking = StudentBooking.builder().bookingId(BOOKING_ID).assessment(assessment)
                .student(student).slot(slot)
                .status(StudentBooking.BookingStatus.BOOKED)
                .allocatedVenueName("Lab Block-2").build();

        lenient().when(userRepository.findByEmail(INSTRUCTOR_EMAIL)).thenReturn(Optional.of(instructor));
        lenient().when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(student));
        lenient().when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        lenient().when(assessmentRepository.findByInstructor_EmailOrderByScheduledAtDesc(INSTRUCTOR_EMAIL))
                .thenReturn(List.of(assessment));
        lenient().when(proctoringSessionRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdAndStatusInOrderByStartedAtDesc(
                        eq(ASSESSMENT_ID), eq(STUDENT_ID), anyList()))
                .thenReturn(List.of());
        lenient().when(bookingNoticeService.retentionHours()).thenReturn(24);
    }

    private AssessmentAttendance attendance(AssessmentAttendance.Status status) {
        return AssessmentAttendance.builder()
                .attendanceId(1L)
                .booking(booking).assessment(assessment).slot(slot).student(student)
                .status(status)
                .createdAt(AssessmentSlotTimeUtil.nowDateTime())
                .updatedAt(AssessmentSlotTimeUtil.nowDateTime())
                .build();
    }

    private void givenTheSeatIsBookedAndVisible() {
        lenient().when(studentBookingRepository
                .findActiveBookingsForAssessments(eq(List.of(ASSESSMENT_ID)), anyCollection()))
                .thenReturn(List.of(booking));
        lenient().when(studentBookingRepository.findByIdForUpdate(BOOKING_ID)).thenReturn(Optional.of(booking));
        lenient().when(studentBookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        // The per-assessment sheet and the mark path use the singular lookup.
        lenient().when(studentBookingRepository
                .findActiveBookingsForAssessment(eq(ASSESSMENT_ID), anyCollection()))
                .thenReturn(List.of(booking));
    }

    // ── default Absent ────────────────────────────────────────────────────

    @Test
    void aSeatWithNoEntryIsAbsentByDefault() {
        givenTheSeatIsBookedAndVisible();
        lenient().when(attendanceRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(Optional.empty());
        lenient().when(attendanceRepository.findByBookingIdForUpdate(BOOKING_ID)).thenReturn(Optional.empty());
        lenient().when(attendanceRepository.save(any(AssessmentAttendance.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        lenient().when(attendanceRepository.findByAssessmentId(ASSESSMENT_ID)).thenReturn(List.of());

        InstructorAttendanceOverviewResponse overview = service.getAttendanceOverview(INSTRUCTOR_EMAIL);

        assertEquals(1, overview.getRows().size());
        assertEquals("ABSENT", overview.getRows().get(0).getStatus());
        assertEquals(1, overview.getSummary().getTotal());
        assertEquals(0, overview.getSummary().getPresent());
        assertEquals(1, overview.getSummary().getAbsent());
    }

    // ── marked Present leaves the list ────────────────────────────────────

    @Test
    void aStudentMarkedPresentLeavesTheListImmediately() {
        givenTheSeatIsBookedAndVisible();
        lenient().when(attendanceRepository.findByBooking_BookingId(BOOKING_ID))
                .thenReturn(Optional.of(attendance(AssessmentAttendance.Status.PRESENT)));
        lenient().when(attendanceRepository.findByAssessmentId(ASSESSMENT_ID))
                .thenReturn(List.of(attendance(AssessmentAttendance.Status.PRESENT)));

        InstructorAttendanceOverviewResponse overview = service.getAttendanceOverview(INSTRUCTOR_EMAIL);

        // Not on the queue any more ...
        assertTrue(overview.getRows().isEmpty(),
                "a student marked present must not stay on the roll-call list");
        // ... but still counted as present, so the instructor sees the class arrived.
        assertEquals(1, overview.getSummary().getPresent());
        assertEquals(1, overview.getSummary().getTotal());
    }

    @Test
    void aMarkedPresentStudentCannotReappearOnALaterRead() {
        givenTheSeatIsBookedAndVisible();
        AssessmentAttendance present = attendance(AssessmentAttendance.Status.PRESENT);
        lenient().when(attendanceRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(Optional.of(present));
        lenient().when(attendanceRepository.findByAssessmentId(ASSESSMENT_ID)).thenReturn(List.of(present));

        // Two consecutive reads (a refresh and a navigation).
        assertTrue(service.getAttendanceOverview(INSTRUCTOR_EMAIL).getRows().isEmpty());
        assertTrue(service.getAttendanceOverview(INSTRUCTOR_EMAIL).getRows().isEmpty());
    }

    // ── an expired seat leaves the list ───────────────────────────────────

    @Test
    void aSeatWhoseSlotHasEndedLeavesTheList() {
        // The slot ended a minute ago.
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        slot = BookingSlot.builder().slotId(9302L)
                .startDateTime(now.minusMinutes(120))
                .endDateTime(now.minusMinutes(60))
                .durationMinutes(60)
                .build();
        booking = StudentBooking.builder().bookingId(BOOKING_ID).assessment(assessment)
                .student(student).slot(slot)
                .status(StudentBooking.BookingStatus.EXPIRED)
                .allocatedVenueName("Lab Block-2").build();

        givenTheSeatIsBookedAndVisible();
        lenient().when(attendanceRepository.findByBooking_BookingId(BOOKING_ID))
                .thenReturn(Optional.of(attendance(AssessmentAttendance.Status.ABSENT)));
        lenient().when(attendanceRepository.findByAssessmentId(ASSESSMENT_ID)).thenReturn(List.of());

        InstructorAttendanceOverviewResponse overview = service.getAttendanceOverview(INSTRUCTOR_EMAIL);

        assertTrue(overview.getRows().isEmpty(),
                "a seat whose slot has ended must not stay on the roll-call list");
    }

    @Test
    void aSlotWithoutAnEndTimeIsExpiredByItsDuration() {
        // No endDateTime, but the slot is 60 minutes long and started 90 minutes
        // ago, so the seat ended 30 minutes ago.
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        slot = BookingSlot.builder().slotId(9302L)
                .startDateTime(now.minusMinutes(90))
                .endDateTime(null)
                .durationMinutes(60)
                .build();
        booking = StudentBooking.builder().bookingId(BOOKING_ID).assessment(assessment)
                .student(student).slot(slot)
                .status(StudentBooking.BookingStatus.EXPIRED)
                .allocatedVenueName("Lab Block-2").build();

        givenTheSeatIsBookedAndVisible();
        lenient().when(attendanceRepository.findByBooking_BookingId(BOOKING_ID))
                .thenReturn(Optional.of(attendance(AssessmentAttendance.Status.ABSENT)));
        lenient().when(attendanceRepository.findByAssessmentId(ASSESSMENT_ID)).thenReturn(List.of());

        assertTrue(service.getAttendanceOverview(INSTRUCTOR_EMAIL).getRows().isEmpty(),
                "the slot's duration must be used when it has no end time");
    }

    // ── the expiry sweep ─────────────────────────────────────────────────

    @Test
    void theSweepRetiresAnEndedSeatButKeepsItsRow() {
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        // The slot ended 30 hours ago, so the configured 24-hour cleanup period
        // has passed too and the entry is formally retired. (A seat that ended
        // INSIDE the cleanup period keeps its row — the seat's history is kept.)
        slot = BookingSlot.builder().slotId(9302L)
                .startDateTime(now.minusMinutes(30 * 60))
                .endDateTime(now.minusMinutes(29 * 60))
                .durationMinutes(60)
                .build();
        AssessmentAttendance ended = AssessmentAttendance.builder()
                .attendanceId(1L).booking(booking).assessment(assessment).slot(slot).student(student)
                .status(AssessmentAttendance.Status.ABSENT)
                .createdAt(now).updatedAt(now).build();
        booking.setSlot(slot);

        when(attendanceRepository.findByExpiredAtIsNull(any())).thenReturn(List.of(ended));
        when(attendanceRepository.save(any(AssessmentAttendance.class))).thenAnswer(inv -> inv.getArgument(0));

        int retired = service.retireExpiredAttendanceEntries();

        assertEquals(1, retired);
        assertNotNull(ended.getExpiredAt(), "the entry must be stamped as expired");
        assertEquals(AssessmentAttendance.Status.ABSENT, ended.getStatus(),
                "the status is history and must not be rewritten");
    }

    @Test
    void theSweepKeepsASeatThatEndedInsideTheCleanupPeriod() {
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        slot = BookingSlot.builder().slotId(9302L)
                .startDateTime(now.minusMinutes(120))
                .endDateTime(now.minusMinutes(60))
                .durationMinutes(60)
                .build();
        AssessmentAttendance ended = AssessmentAttendance.builder()
                .attendanceId(1L).booking(booking).assessment(assessment).slot(slot).student(student)
                .status(AssessmentAttendance.Status.ABSENT)
                .createdAt(now).updatedAt(now).build();
        booking.setSlot(slot);

        when(attendanceRepository.findByExpiredAtIsNull(any())).thenReturn(List.of(ended));
        when(attendanceRepository.save(any(AssessmentAttendance.class))).thenAnswer(inv -> inv.getArgument(0));

        assertEquals(0, service.retireExpiredAttendanceEntries(),
                "the seat's history is kept for the configured cleanup period");
        assertNull(ended.getExpiredAt());
    }

    @Test
    void theSweepLeavesALiveSeatAlone() {
        when(attendanceRepository.findByExpiredAtIsNull(any()))
                .thenReturn(List.of(attendance(AssessmentAttendance.Status.ABSENT)));
        when(attendanceRepository.save(any(AssessmentAttendance.class))).thenAnswer(inv -> inv.getArgument(0));

        assertEquals(0, service.retireExpiredAttendanceEntries());
    }

    @Test
    void anExpiredEntryIsNeverListedAgain() {
        givenTheSeatIsBookedAndVisible();
        AssessmentAttendance expired = attendance(AssessmentAttendance.Status.ABSENT);
        expired.setExpiredAt(AssessmentSlotTimeUtil.nowDateTime());
        lenient().when(attendanceRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(Optional.of(expired));
        lenient().when(attendanceRepository.findByAssessmentId(ASSESSMENT_ID)).thenReturn(List.of(expired));

        assertTrue(service.getAttendanceOverview(INSTRUCTOR_EMAIL).getRows().isEmpty(),
                "an expired entry must not come back onto the list");
    }

    // ── marking ──────────────────────────────────────────────────────────

    @Test
    void markingPresentRecordsTheInstructorAndTheTime() {
        givenTheSeatIsBookedAndVisible();
        AssessmentAttendance existing = attendance(AssessmentAttendance.Status.ABSENT);
        lenient().when(attendanceRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(Optional.of(existing));
        lenient().when(attendanceRepository.findByAssessmentId(ASSESSMENT_ID)).thenReturn(List.of(existing));
        lenient().when(attendanceRepository.save(any(AssessmentAttendance.class))).thenAnswer(inv -> inv.getArgument(0));

        MarkAttendanceRequest request = MarkAttendanceRequest.builder()
                .entries(List.of(MarkAttendanceRequest.Entry.builder()
                        .bookingId(BOOKING_ID).status("PRESENT").build()))
                .build();
        service.markAttendance(ASSESSMENT_ID, request, INSTRUCTOR_EMAIL);

        assertEquals(AssessmentAttendance.Status.PRESENT, existing.getStatus());
        assertEquals(instructor, existing.getMarkedBy());
        assertNotNull(existing.getMarkedAt());
    }

    @Test
    void markingABookingOfAnotherAssessmentIsRefused() {
        givenTheSeatIsBookedAndVisible();
        lenient().when(attendanceRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(Optional.empty());
        lenient().when(studentBookingRepository.findById(4242L)).thenReturn(Optional.empty());

        MarkAttendanceRequest request = MarkAttendanceRequest.builder()
                .entries(List.of(MarkAttendanceRequest.Entry.builder()
                        .bookingId(4242L).status("PRESENT").build()))
                .build();

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.markAttendance(ASSESSMENT_ID, request, INSTRUCTOR_EMAIL));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void anUnknownStatusIsRefused() {
        givenTheSeatIsBookedAndVisible();
        lenient().when(attendanceRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(Optional.empty());

        MarkAttendanceRequest request = MarkAttendanceRequest.builder()
                .entries(List.of(MarkAttendanceRequest.Entry.builder()
                        .bookingId(BOOKING_ID).status("MAYBE").build()))
                .build();

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.markAttendance(ASSESSMENT_ID, request, INSTRUCTOR_EMAIL));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    // ── the launch gate is unchanged ─────────────────────────────────────

    @Test
    void theLaunchGateStillRefusesAnAbsentStudent() {
        lenient().when(attendanceRepository.findByBooking_BookingId(BOOKING_ID))
                .thenReturn(Optional.of(attendance(AssessmentAttendance.Status.ABSENT)));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.assertPresentForLaunch(booking));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void theLaunchGateLetsAMarkedPresentStudentThrough() {
        lenient().when(attendanceRepository.findByBooking_BookingId(BOOKING_ID))
                .thenReturn(Optional.of(attendance(AssessmentAttendance.Status.PRESENT)));

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(
                () -> service.assertPresentForLaunch(booking));
    }
}
