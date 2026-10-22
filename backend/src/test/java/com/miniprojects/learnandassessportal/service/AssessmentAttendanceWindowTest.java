package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.InstructorAttendanceResponse;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttendanceRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The attendance card's visibility window.
 *
 * <p>Two deadlines, both owned by the backend and both derived from the slot itself:</p>
 * <ul>
 *   <li><b>Appears</b> 15 minutes before the slot starts, so a student who walks
 *       in early is already on the sheet the instructor is holding.</li>
 *   <li><b>Disappears</b> when the SLOT ENDS. The roll call is a queue of students
 *       still waiting to be marked: a student the instructor has already marked Present
 *       leaves it immediately, and a seat whose slot has ended leaves it too — the
 *       exam is over for that student. The admin's
 *       {@code system_settings.booking_slot_cleanup_hours} still governs how long the
 *       SEAT (and this entry's history) is retained afterwards, but it no longer keeps
 *       a never-marked student on the instructor's list for another whole day.</li>
 * </ul>
 *
 * <p>The three regressions this pins:</p>
 * <ul>
 *   <li><b>Vaporising at slot end.</b> {@code BookingEngine.expireActiveBookings} flips a
 *       booking to EXPIRED the moment its slot ends. If the roll-call asks only for ACTIVE
 *       bookings the card disappears exactly when the instructor still needs it, and the
 *       cleanup setting becomes meaningless to this screen.</li>
 *   <li><b>Client-side expiry.</b> Computing the deadline in the browser would let a wrong
 *       clock, a suspended tab or a hand-crafted payload decide whether a student is on the
 *       sheet. The window is computed here, once, in the slot's own timezone.</li>
 *   <li><b>Hiding real seats.</b> A missing slot, a null start/end or an unwired settings
 *       reader must never remove a booking — a student standing at the venue cannot be
 *       allowed to disappear because a foreign key was null.</li>
 * </ul>
 *
 * <p>Slots are built relative to {@link AssessmentSlotTimeUtil#nowDateTime()} rather than
 * {@code LocalDateTime.now()}, so the test is correct whatever the JVM timezone is — the
 * production clock is Asia/Kolkata.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentAttendanceWindowTest {

    private static final Long ASSESSMENT_ID = 6098L;
    private static final String INSTRUCTOR_EMAIL = "owner@example.com";
    private static final int RETENTION_HOURS = 24;

    @Mock private AssessmentAttendanceRepository attendanceRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private ProctoringSessionRepository proctoringSessionRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;
    @Mock private BookingNoticeService bookingNoticeService;

    @InjectMocks private AssessmentAttendanceService service;

    private final java.util.Map<Long, StudentBooking> stubbedBookings = new java.util.LinkedHashMap<>();

    private Assessment assessment;
    private User instructor;
    private User student;

    @BeforeEach
    void setUp() {
        instructor = User.builder().userId(2).email(INSTRUCTOR_EMAIL).fullName("Owner Instructor")
                .role(User.Role.INSTRUCTOR).build();
        student = User.builder().userId(46).email("student@example.com").fullName("Sita Rama")
                .role(User.Role.STUDENT).rollNumber("22CS0142").department("CSE")
                .year("3").semester("6").build();
        assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Coding Final")
                .instructor(instructor).build();

        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(java.util.Optional.of(assessment));
        when(userRepository.findByEmail(INSTRUCTOR_EMAIL)).thenReturn(java.util.Optional.of(instructor));
        when(bookingNoticeService.retentionHours()).thenReturn(RETENTION_HOURS);
        when(attendanceRepository.findByAssessmentId(ASSESSMENT_ID)).thenReturn(List.of());
        lenient().when(attendanceRepository.save(any(com.miniprojects.learnandassessportal.model.AssessmentAttendance.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        lenient().when(studentBookingRepository.findByIdForUpdate(any()))
                .thenAnswer(inv -> java.util.Optional.ofNullable(stubbedBookings.get(inv.getArgument(0))));
        lenient().when(attendanceRepository.findByBookingIdForUpdate(any()))
                .thenAnswer(inv -> attendanceRepository.findByBooking_BookingId(inv.getArgument(0)));
        lenient().when(attendanceRepository.findByBooking_BookingId(any()))
                .thenReturn(java.util.Optional.empty());
    }

    // ─── appearance ────────────────────────────────────────────────────────────

    /**
     * The whole point of the lead: the instructor opens the sheet a quarter of an hour
     * early and the student who is already standing there is on it.
     */
    @Test
    void aCardAppearsFifteenMinutesBeforeTheSlotStarts() {
        StudentBooking openingInTen = booking(601L, minutesFromNow(10), minutesFromNow(70),
                StudentBooking.BookingStatus.BOOKED);
        StudentBooking openingInHalfAnHour = booking(602L, minutesFromNow(30), minutesFromNow(90),
                StudentBooking.BookingStatus.BOOKED);
        stubRollCall(List.of(openingInTen, openingInHalfAnHour));

        List<InstructorAttendanceResponse.Row> rows = rollCall();

        assertEquals(1, rows.size(), "a seat that opens in 30 minutes is not on the sheet yet");
        assertEquals(601L, rows.get(0).getBookingId());
    }

    /** A live slot is unconditionally visible — no boundary case can hide it mid-exam. */
    @Test
    void aCardIsVisibleWhileTheSlotIsRunning() {
        stubRollCall(List.of(booking(601L, minutesFromNow(-30), minutesFromNow(30),
                StudentBooking.BookingStatus.IN_PROGRESS)));

        assertEquals(1, rollCall().size());
    }

    // ─── removal ───────────────────────────────────────────────────────────────

    /**
     * The slot ending retires the seat from the ACTIVE list.
     *
     * <p>The list is a queue of students still waiting to be marked. Once the exam
     * is over for that slot the student is no longer waiting, and keeping them on
     * the sheet only asks the instructor to mark a student who can no longer
     * launch. The cleanup period still governs how long the seat and its history
     * are RETAINED — it just no longer keeps the card on the list.</p>
     */
    @Test
    void aCardLeavesTheListWhenTheSlotEnds() {
        StudentBooking expiredTwoHoursAgo = booking(601L, hoursFromNow(-3), hoursFromNow(-2),
                StudentBooking.BookingStatus.EXPIRED);
        stubRollCall(List.of(expiredTwoHoursAgo));

        assertTrue(rollCall().isEmpty(),
                "a seat whose slot has ended must not stay on the roll-call list");
    }

    @Test
    void aCardDisappearsOnceTheCleanupPeriodEnds() {
        StudentBooking expiredYesterday = booking(601L, hoursFromNow(-26), hoursFromNow(-25),
                StudentBooking.BookingStatus.EXPIRED);
        stubRollCall(List.of(expiredYesterday));

        assertTrue(rollCall().isEmpty(),
                "past slot end + cleanup hours the seat must leave the sheet");
    }

    /**
     * Zero (or negative) is the documented "auto-cleanup disabled" value — it
     * switches off the DELETION of the seat, not the roll call. The seat still
     * ended, so the card still leaves the list; what never happens is the seat's
     * history being swept away.
     */
    @Test
    void aNonPositiveRetentionStillEndsTheSeatButKeepsItsHistory() {
        when(bookingNoticeService.retentionHours()).thenReturn(0);
        stubRollCall(List.of(booking(601L, hoursFromNow(-1000), hoursFromNow(-999),
                StudentBooking.BookingStatus.EXPIRED)));

        assertTrue(rollCall().isEmpty(),
                "cleanup disabled must not keep a finished seat on the roll-call list");
    }

    /** An unwired retention reader must not change the LIST either — the list is slot-based. */
    @Test
    void anUnavailableRetentionReaderStillEndsTheSeat() {
        when(bookingNoticeService.retentionHours()).thenReturn(null);
        stubRollCall(List.of(booking(601L, hoursFromNow(-1000), hoursFromNow(-999),
                StudentBooking.BookingStatus.EXPIRED)));

        assertTrue(rollCall().isEmpty(),
                "an unknown retention must not keep a finished seat on the roll-call list");
    }

    // ─── never hide a real seat ────────────────────────────────────────────────

    @Test
    void aBookingWithNoSlotIsNeverHidden() {
        StudentBooking slotless = StudentBooking.builder().bookingId(601L).assessment(assessment)
                .student(student).status(StudentBooking.BookingStatus.BOOKED).build();
        stubRollCall(List.of(slotless));

        assertEquals(1, rollCall().size(),
                "missing timing data must not strand a student who is standing at the venue");
    }

    // ─── status set ────────────────────────────────────────────────────────────

    /**
     * The repository is asked for EXPIRED bookings too, or the two tests above could only
     * pass by accident of the fixture never reaching the sweep.
     */
    @Test
    void theRollCallAsksForExpiredBookingsAsWellAsActiveOnes() {
        stubRollCall(List.of());

        rollCall();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<StudentBooking.BookingStatus>> statuses =
                ArgumentCaptor.forClass(Collection.class);
        verify(studentBookingRepository).findActiveBookingsForAssessment(eq(ASSESSMENT_ID),
                statuses.capture());
        assertTrue(statuses.getValue().contains(StudentBooking.BookingStatus.EXPIRED),
                "a booking expires at slot END but must stay on the sheet until retention ends");
        assertTrue(statuses.getValue().contains(StudentBooking.BookingStatus.BOOKED));
        assertFalse(statuses.getValue().contains(StudentBooking.BookingStatus.CANCELLED),
                "a released seat is not somebody to roll call");
    }

    // ─── marking follows the same window ──────────────────────────────────────

    /**
     * An instructor posting from a stale sheet gets a reason instead of a bare 404, and a
     * booking on another assessment still reveals nothing about that assessment.
     */
    @Test
    void markingASeatOutsideTheWindowIsRefusedWithAReason() {
        StudentBooking notYetOpen = booking(601L, minutesFromNow(30), minutesFromNow(90),
                StudentBooking.BookingStatus.BOOKED);
        stubRollCall(List.of(notYetOpen));
        when(studentBookingRepository.findById(601L)).thenReturn(java.util.Optional.of(notYetOpen));

        var request = com.miniprojects.learnandassessportal.dto.MarkAttendanceRequest.builder()
                .entries(List.of(com.miniprojects.learnandassessportal.dto.MarkAttendanceRequest.Entry
                        .builder().bookingId(601L).status("PRESENT").build()))
                .build();

        var ex = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.markAttendance(ASSESSMENT_ID, request, INSTRUCTOR_EMAIL));

        assertEquals(409, ex.getStatusCode().value());
        assertTrue(ex.getReason().contains("attendance window"), ex.getReason());
        verify(attendanceRepository, never())
                .save(any(com.miniprojects.learnandassessportal.model.AssessmentAttendance.class));
    }

    /** A booking that is simply not on this assessment stays a 404 — no cross-assessment hint. */
    @Test
    void markingABookingFromAnotherAssessmentStillReturnsNotFound() {
        stubRollCall(List.of(booking(601L, minutesFromNow(-10), minutesFromNow(50),
                StudentBooking.BookingStatus.BOOKED)));
        when(studentBookingRepository.findById(777L)).thenReturn(java.util.Optional.empty());

        var request = com.miniprojects.learnandassessportal.dto.MarkAttendanceRequest.builder()
                .entries(List.of(com.miniprojects.learnandassessportal.dto.MarkAttendanceRequest.Entry
                        .builder().bookingId(777L).status("PRESENT").build()))
                .build();

        var ex = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.markAttendance(ASSESSMENT_ID, request, INSTRUCTOR_EMAIL));

        assertEquals(404, ex.getStatusCode().value());
    }

    // ─── the same window on the cross-course overview ──────────────────────────

    @Test
    void theOverviewAppliesTheSameWindow() {
        when(assessmentRepository.findByInstructor_EmailOrderByScheduledAtDesc(INSTRUCTOR_EMAIL))
                .thenReturn(List.of(assessment));
        List<StudentBooking> bookings = List.of(
                        booking(601L, minutesFromNow(-5), minutesFromNow(55),
                                StudentBooking.BookingStatus.IN_PROGRESS),
                        booking(602L, minutesFromNow(45), minutesFromNow(105),
                                StudentBooking.BookingStatus.BOOKED),
                        booking(603L, hoursFromNow(-40), hoursFromNow(-39),
                                StudentBooking.BookingStatus.EXPIRED));
        register(bookings);
        when(studentBookingRepository.findActiveBookingsForAssessments(anyCollection(), anyCollection()))
                .thenReturn(bookings);

        var out = service.getAttendanceOverview(INSTRUCTOR_EMAIL);

        assertEquals(1, out.getRows().size(), "only the live seat belongs on the sheet");
        assertEquals(601L, out.getRows().get(0).getBookingId());
    }

    // ─── helpers ───────────────────────────────────────────────────────────────

    private List<InstructorAttendanceResponse.Row> rollCall() {
        return service.getAttendanceForAssessment(ASSESSMENT_ID, INSTRUCTOR_EMAIL).getRows();
    }

    private void stubRollCall(List<StudentBooking> bookings) {
        when(studentBookingRepository.findActiveBookingsForAssessment(eq(ASSESSMENT_ID), anyCollection()))
                .thenReturn(bookings);
        register(bookings);
    }

    /**
     * Makes each booking resolvable by id, the way the real repository answers — both the
     * plain read that answers "does this id belong to my assessment?" and the locked read
     * that materialises its default ABSENT row.
     */
    private void register(List<StudentBooking> bookings) {
        for (StudentBooking b : bookings) {
            stubbedBookings.put(b.getBookingId(), b);
            lenient().when(studentBookingRepository.findById(b.getBookingId()))
                    .thenReturn(java.util.Optional.of(b));
        }
    }

    private StudentBooking booking(Long id, LocalDateTime start, LocalDateTime end,
                                    StudentBooking.BookingStatus status) {
        BookingSlot slot = BookingSlot.builder().slotId(30L + id)
                .startDateTime(start).endDateTime(end).build();
        return StudentBooking.builder().bookingId(id).assessment(assessment).student(student).slot(slot)
                .status(status).allocatedVenueName("Lab Block-2").build();
    }

    private static LocalDateTime minutesFromNow(int minutes) {
        return AssessmentSlotTimeUtil.nowDateTime().plusMinutes(minutes);
    }

    private static LocalDateTime hoursFromNow(int hours) {
        return AssessmentSlotTimeUtil.nowDateTime().plusHours(hours);
    }
}
