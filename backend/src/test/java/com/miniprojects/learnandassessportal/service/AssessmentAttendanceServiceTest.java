package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.InstructorAttendanceResponse;
import com.miniprojects.learnandassessportal.dto.MarkAttendanceRequest;
import com.miniprojects.learnandassessportal.dto.StudentAttendanceResponse;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentAttendance;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The security contract of instructor-marked attendance.
 *
 * <p>Attendance previously lived entirely in the browser ({@code useState('PRESENT')} plus
 * Present/Absent buttons). The regression these tests exist to prevent is a return to any
 * of the following:</p>
 * <ul>
 *   <li>an unmarked (or missing) student being treated as allowed to start,</li>
 *   <li>a student being able to mark themselves present,</li>
 *   <li>a booking from a different assessment being markable,</li>
 *   <li>an already-started attempt being locked out by the launch gate.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentAttendanceServiceTest {

    private static final Long ASSESSMENT_ID = 6098L;
    private static final Long BOOKING_ID = 501L;
    private static final Long OTHER_BOOKING_ID = 777L;
    private static final Long ATTENDANCE_ID = 900L;
    private static final Integer STUDENT_ID = 46;
    private static final String STUDENT_EMAIL = "student@example.com";
    private static final String INSTRUCTOR_EMAIL = "owner@example.com";

    @Mock private AssessmentAttendanceRepository attendanceRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private ProctoringSessionRepository proctoringSessionRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;
    @Mock private AssessmentAttemptRepository attemptRepository;

    @InjectMocks private AssessmentAttendanceService service;

    private Assessment assessment;
    private StudentBooking booking;
    private User student;
    private User instructor;

    @BeforeEach
    void setUp() {
        User owner = User.builder().userId(2).email(INSTRUCTOR_EMAIL).fullName("Owner Instructor")
                .role(User.Role.INSTRUCTOR).build();
        assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Coding Final")
                .instructor(owner).build();

        // year/semester are String columns in User (year is a reserved word, so it is quoted).
        student = User.builder().userId(STUDENT_ID).email(STUDENT_EMAIL).fullName("Sita Rama")
                .role(User.Role.STUDENT).rollNumber("22CS0142").department("CSE")
                .year("3").semester("6").build();
        instructor = owner;

        // A LIVE slot (started 5 minutes ago, running for another 55). A fixed past
        // date would make every seat "over" (EXPIRED) and break the waiting-seat
        // premise, so the fixture has to be inside the slot's own window.
        BookingSlot slot = BookingSlot.builder().slotId(31L)
                .startDateTime(AssessmentSlotTimeUtil.nowDateTime().minusMinutes(5))
                .endDateTime(AssessmentSlotTimeUtil.nowDateTime().plusMinutes(55))
                .durationMinutes(60)
                .build();

        // Venue is stamped on the BOOKING at allocation time, not on the slot — the slot
        // only carries the window, because one window can serve several venues.
        booking = StudentBooking.builder().bookingId(BOOKING_ID).assessment(assessment)
                .student(student).slot(slot).status(StudentBooking.BookingStatus.BOOKED)
                .allocatedVenueName("Lab Block-2")
                .build();

        when(userRepository.findByEmail(STUDENT_EMAIL)).thenReturn(Optional.of(student));
        when(userRepository.findByEmail(INSTRUCTOR_EMAIL)).thenReturn(Optional.of(instructor));
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        lenient().when(studentBookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        // Default-attendance materialisation takes an exclusive lock on the booking row before
        // creating the ABSENT row, so this lock-read must resolve for every unmarked seat.
        lenient().when(studentBookingRepository.findByIdForUpdate(BOOKING_ID)).thenReturn(Optional.of(booking));
        // The create-if-absent branch re-reads under a CURRENT read; empty here means "nobody
        // beat us to it", which is the path these tests are exercising.
        lenient().when(attendanceRepository.findByBookingIdForUpdate(BOOKING_ID))
                .thenAnswer(inv -> attendanceRepository.findByBooking_BookingId(BOOKING_ID));
        // Two distinct lookups feed two distinct views: the single-active-booking list backs
        // "this student's own status / launch gate", the assessment-wide list backs the
        // roll-call sheet. Both must return the seat.
        lenient().when(studentBookingRepository.findActiveBooking(STUDENT_ID, ASSESSMENT_ID))
                .thenReturn(List.of(booking));
        lenient().when(studentBookingRepository
                .findActiveBookingsForAssessment(eq(ASSESSMENT_ID), anyCollection()))
                .thenReturn(List.of(booking));
        lenient().when(attendanceRepository.findByAssessmentId(ASSESSMENT_ID)).thenReturn(List.of());
        // Default save behaviour: an unset mock returns null, which would make every
        // lazy-create path NPE on the row it just persisted.
        lenient().when(attendanceRepository.save(any(AssessmentAttendance.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    private AssessmentAttendance attendanceWith(AssessmentAttendance.Status status) {
        return AssessmentAttendance.builder()
                .attendanceId(ATTENDANCE_ID)
                .booking(booking).assessment(assessment).student(student)
                .status(status)
                .markedBy(status == AssessmentAttendance.Status.PRESENT ? instructor : null)
                .markedAt(status == AssessmentAttendance.Status.PRESENT ? java.time.LocalDateTime.now() : null)
                .build();
    }

    // ─── Default ABSENT ────────────────────────────────────────────

    @Test
    void missingAttendanceRowBlocksLaunch() {
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.assertPresentForLaunch(booking));

        assertEquals(403, ex.getStatusCode().value());
        assertTrue(ex.getReason().toLowerCase().contains("attendance pending"));
    }

    @Test
    void absentStatusBlocksLaunch() {
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID))
                .thenReturn(Optional.of(attendanceWith(AssessmentAttendance.Status.ABSENT)));

        assertThrows(ResponseStatusException.class, () -> service.assertPresentForLaunch(booking));
    }

    @Test
    void vanishedBookingDuringMaterialisationIsNotFoundRatherThanAnAbsentRow() {
        // The seat row is deleted between the first read and the locked re-read. Fails closed
        // as 404 rather than inventing an ABSENT row for a booking that no longer exists.
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(Optional.empty());
        when(studentBookingRepository.findByIdForUpdate(BOOKING_ID)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.getMyAttendance(ASSESSMENT_ID, STUDENT_EMAIL));

        assertEquals(404, ex.getStatusCode().value());
        verify(attendanceRepository, never()).save(any(AssessmentAttendance.class));
    }

    @Test
    void presentStatusAllowsLaunch() {
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID))
                .thenReturn(Optional.of(attendanceWith(AssessmentAttendance.Status.PRESENT)));

        service.assertPresentForLaunch(booking); // must not throw
    }

    @Test
    void noActiveBookingBlocksLaunch() {
        // resolveActiveBooking reads findActiveBooking (the single-seat lookup), not the
        // assessment-wide roll-call list, so this must override that one.
        when(studentBookingRepository.findActiveBooking(STUDENT_ID, ASSESSMENT_ID))
                .thenReturn(List.of());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.assertPresentForLaunch(ASSESSMENT_ID, STUDENT_ID));

        assertEquals(403, ex.getStatusCode().value());
        assertTrue(ex.getReason().toLowerCase().contains("no active booking"));
    }

    @Test
    void studentReadCreatesAbsentRowSoInstructorSeesThem() {
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(Optional.empty());
        when(attendanceRepository.save(any(AssessmentAttendance.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        StudentAttendanceResponse res = service.getMyAttendance(ASSESSMENT_ID, STUDENT_EMAIL);

        assertNotNull(res);
        assertEquals("ABSENT", res.getStatus());
        assertFalse(res.getCanLaunch());
        // The row must be persisted on read, otherwise the student is invisible on the
        // instructor's roll-call rather than present-and-absent.
        verify(attendanceRepository).save(any(AssessmentAttendance.class));
    }

    @Test
    void studentReadSeesPresentAndIsAllowedToLaunch() {
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID))
                .thenReturn(Optional.of(attendanceWith(AssessmentAttendance.Status.PRESENT)));

        StudentAttendanceResponse res = service.getMyAttendance(ASSESSMENT_ID, STUDENT_EMAIL);

        assertEquals("PRESENT", res.getStatus());
        assertTrue(res.getCanLaunch());
        // Exactly the seven permitted identity/slot details, plus status fields.
        assertEquals("Sita Rama", res.getStudentName());
        assertEquals("22CS0142", res.getRegistrationNumber());
        assertEquals("CSE", res.getDepartment());
        assertNotNull(res.getAcademicYear());
        assertEquals("Lab Block-2", res.getVenueName());
        assertNotNull(res.getSlotStart());
        assertNotNull(res.getSlotEnd());
    }

    // ─── Only the owner may write ──────────────────────────────────

    @Test
    void markingRequiresAssessmentOwnership() {
        MarkAttendanceRequest req = MarkAttendanceRequest.builder()
                .entries(List.of(MarkAttendanceRequest.Entry.builder()
                        .bookingId(BOOKING_ID).status("PRESENT").build()))
                .build();

        org.mockito.Mockito.doThrow(new ResponseStatusException(
                org.springframework.http.HttpStatus.FORBIDDEN, "You do not own this assessment"))
                .when(authorizationPolicyService).assertAssessmentOwner(ASSESSMENT_ID, "someone.else@example.com");

        assertThrows(ResponseStatusException.class,
                () -> service.markAttendance(ASSESSMENT_ID, req, "someone.else@example.com"));

        // Nothing may be written when ownership fails.
        verify(attendanceRepository, never()).save(any(AssessmentAttendance.class));
    }

    @Test
    void bookingFromAnotherAssessmentIsRejected() {
        MarkAttendanceRequest req = MarkAttendanceRequest.builder()
                .entries(List.of(MarkAttendanceRequest.Entry.builder()
                        .bookingId(OTHER_BOOKING_ID).status("PRESENT").build()))
                .build();

        // Only BOOKING_ID is on this assessment's roll-call.
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.markAttendance(ASSESSMENT_ID, req, INSTRUCTOR_EMAIL));

        assertEquals(404, ex.getStatusCode().value());
        verify(attendanceRepository, never()).save(any(AssessmentAttendance.class));
    }

    @Test
    void emptyEntriesRejected() {
        MarkAttendanceRequest req = MarkAttendanceRequest.builder().entries(List.of()).build();

        assertThrows(ResponseStatusException.class,
                () -> service.markAttendance(ASSESSMENT_ID, req, INSTRUCTOR_EMAIL));
    }

    @Test
    void unknownStatusRejected() {
        MarkAttendanceRequest req = MarkAttendanceRequest.builder()
                .entries(List.of(MarkAttendanceRequest.Entry.builder()
                        .bookingId(BOOKING_ID).status("MAYBE").build()))
                .build();

        assertThrows(ResponseStatusException.class,
                () -> service.markAttendance(ASSESSMENT_ID, req, INSTRUCTOR_EMAIL));
    }

    @Test
    void markingPresentPersistsStatusAndAuditFields() {
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(Optional.empty());
        when(attendanceRepository.save(any(AssessmentAttendance.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        MarkAttendanceRequest req = MarkAttendanceRequest.builder()
                .entries(List.of(MarkAttendanceRequest.Entry.builder()
                        .bookingId(BOOKING_ID).status("PRESENT").build()))
                .build();

        service.markAttendance(ASSESSMENT_ID, req, INSTRUCTOR_EMAIL);

        org.mockito.ArgumentCaptor<AssessmentAttendance> captor =
                org.mockito.ArgumentCaptor.forClass(AssessmentAttendance.class);
        verify(attendanceRepository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());

        AssessmentAttendance saved = captor.getAllValues().get(0);
        assertEquals(AssessmentAttendance.Status.PRESENT, saved.getStatus());
        assertEquals(instructor, saved.getMarkedBy());
        assertNotNull(saved.getMarkedAt());
    }

    // ─── Roll-call view ────────────────────────────────────────────

    @Test
    void rollCallListsEveryBookedStudentWithSummaryCounts() {
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID))
                .thenReturn(Optional.of(attendanceWith(AssessmentAttendance.Status.PRESENT)));

        InstructorAttendanceResponse res = service.getAttendanceForAssessment(ASSESSMENT_ID, INSTRUCTOR_EMAIL);

        assertEquals(1, res.getRows().size());
        InstructorAttendanceResponse.Row row = res.getRows().get(0);
        assertEquals(BOOKING_ID, row.getBookingId());
        assertEquals("PRESENT", row.getStatus());
        assertEquals(1L, res.getSummary().getPresent());
        assertEquals(0L, res.getSummary().getAbsent());
        assertEquals(1L, res.getSummary().getTotal());
    }

    @Test
    void unmarkedStudentAppearsAsAbsentOnRollCall() {
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(Optional.empty());
        when(attendanceRepository.save(any(AssessmentAttendance.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        InstructorAttendanceResponse res = service.getAttendanceForAssessment(ASSESSMENT_ID, INSTRUCTOR_EMAIL);

        assertEquals("ABSENT", res.getRows().get(0).getStatus());
        assertEquals(1L, res.getSummary().getAbsent());
    }

    @Test
    void alreadyStartedSessionFlagsPresentAsNotLate() {
        ProctoringSession started = ProctoringSession.builder()
                .sessionId("sess-1")
                .status(ProctoringSession.SessionStatus.IN_PROGRESS)
                .build();
        when(proctoringSessionRepository
                .findByBookingIdAndStatusInOrderByStartedAtDesc(
                        eq(BOOKING_ID), anyList()))
                .thenReturn(List.of(started));

        InstructorAttendanceResponse res = service.getAttendanceForAssessment(ASSESSMENT_ID, INSTRUCTOR_EMAIL);

        assertTrue(res.getRows().get(0).getSessionStarted());
    }

    @Test
    void rejectedSessionDoesNotCountAsAttendance() {
        // REJECTED must NOT be treated as attendance evidence. The exclusion lives in the status
        // set the service passes to the query, so assert on that set: if REJECTED were ever
        // added to STARTED_SESSION_STATUSES this stub stops matching and the flag flips.
        AtomicReference<List<ProctoringSession.SessionStatus>> queried = new AtomicReference<>();
        when(proctoringSessionRepository
                .findByBookingIdAndStatusInOrderByStartedAtDesc(
                        eq(BOOKING_ID), anyList()))
                .thenAnswer(inv -> {
                    queried.set(new ArrayList<>(inv.getArgument(1)));
                    // A REJECTED-only history returns nothing under a correct status set.
                    return List.of();
                });

        assertFalse(service.getAttendanceForAssessment(ASSESSMENT_ID, INSTRUCTOR_EMAIL)
                .getRows().get(0).getSessionStarted());

        assertNotNull(queried.get());
        assertFalse(queried.get().contains(ProctoringSession.SessionStatus.REJECTED),
                "REJECTED sessions must never count as attendance evidence");
        assertTrue(queried.get().contains(ProctoringSession.SessionStatus.IN_PROGRESS),
                "an in-progress session is attendance evidence");
    }

    @Test
    void preStartSessionDoesNotCountAsStarted() {
        // A setup-complete (APPROVED) row exists before the student launches
        // anything — it proves setup, not starting. If it were ever re-added to
        // STARTED_SESSION_STATUSES this stub stops matching and the flag flips.
        AtomicReference<List<ProctoringSession.SessionStatus>> queried = new AtomicReference<>();
        when(proctoringSessionRepository
                .findByBookingIdAndStatusInOrderByStartedAtDesc(
                        eq(BOOKING_ID), anyList()))
                .thenAnswer(inv -> {
                    queried.set(new ArrayList<>(inv.getArgument(1)));
                    return List.of();
                });

        assertFalse(service.getAttendanceForAssessment(ASSESSMENT_ID, INSTRUCTOR_EMAIL)
                .getRows().get(0).getSessionStarted());

        assertNotNull(queried.get());
        assertFalse(queried.get().contains(ProctoringSession.SessionStatus.APPROVED),
                "a setup-complete-but-unlaunched session is not evidence the exam was started");
    }

    @Test
    void presentMarkDoesNotResurrectTerminatedSession() {
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(Optional.empty());
        when(attendanceRepository.save(any(AssessmentAttendance.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        ProctoringSession terminated = ProctoringSession.builder()
                .sessionId("sess-terminated")
                .status(ProctoringSession.SessionStatus.TERMINATED)
                .build();
        when(proctoringSessionRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByStartedAtDesc(
                        ASSESSMENT_ID, STUDENT_ID))
                .thenReturn(Optional.of(terminated));

        MarkAttendanceRequest req = MarkAttendanceRequest.builder()
                .entries(List.of(MarkAttendanceRequest.Entry.builder()
                        .bookingId(BOOKING_ID).status("PRESENT").build()))
                .build();

        service.markAttendance(ASSESSMENT_ID, req, INSTRUCTOR_EMAIL);

        // The attendance row itself is still recorded PRESENT ...
        org.mockito.ArgumentCaptor<AssessmentAttendance> captor =
                org.mockito.ArgumentCaptor.forClass(AssessmentAttendance.class);
        verify(attendanceRepository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        assertEquals(AssessmentAttendance.Status.PRESENT, captor.getAllValues().get(0).getStatus());
        // ... but the terminal session is untouched: resume it via override, not roll-call.
        assertEquals(ProctoringSession.SessionStatus.TERMINATED, terminated.getStatus());
        verify(proctoringSessionRepository, never()).save(any(ProctoringSession.class));
    }

    @Test
    void absentMarkDoesNotKillLiveSession() {
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID))
                .thenReturn(Optional.of(attendanceWith(AssessmentAttendance.Status.PRESENT)));
        ProctoringSession live = ProctoringSession.builder()
                .sessionId("sess-live")
                .status(ProctoringSession.SessionStatus.IN_PROGRESS)
                .build();
        when(proctoringSessionRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByStartedAtDesc(
                        ASSESSMENT_ID, STUDENT_ID))
                .thenReturn(Optional.of(live));

        MarkAttendanceRequest req = MarkAttendanceRequest.builder()
                .entries(List.of(MarkAttendanceRequest.Entry.builder()
                        .bookingId(BOOKING_ID).status("ABSENT").build()))
                .build();

        service.markAttendance(ASSESSMENT_ID, req, INSTRUCTOR_EMAIL);

        assertEquals(ProctoringSession.SessionStatus.IN_PROGRESS, live.getStatus());
        verify(proctoringSessionRepository, never()).save(any(ProctoringSession.class));
    }

    @Test
    void attendanceMarkNeverWritesToTheProctoringSession() {
        // The attendance row IS the approval. The student's proctoring session is
        // their own object (created when they open the setup page) and the launch
        // gate reads the attendance row — so marking attendance must not touch
        // the session at all. Mirroring the decision onto it was duplicate (and
        // conflicting) approval logic.
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(Optional.empty());
        when(attendanceRepository.save(any(AssessmentAttendance.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        MarkAttendanceRequest req = MarkAttendanceRequest.builder()
                .entries(List.of(MarkAttendanceRequest.Entry.builder()
                        .bookingId(BOOKING_ID).status("PRESENT").build()))
                .build();

        service.markAttendance(ASSESSMENT_ID, req, INSTRUCTOR_EMAIL);

        // The attendance row is written ...
        org.mockito.ArgumentCaptor<AssessmentAttendance> captor =
                org.mockito.ArgumentCaptor.forClass(AssessmentAttendance.class);
        verify(attendanceRepository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        assertEquals(AssessmentAttendance.Status.PRESENT, captor.getAllValues().get(0).getStatus());
        // ... and nothing else is.
        verify(proctoringSessionRepository, never()).save(any(ProctoringSession.class));
    }

    @Test
    void attendanceMarkDoesNotCreateASessionForAStudentWhoHasNone() {
        // Regression guard for the bug the approval bridge caused: marking a
        // student PRESENT used to CREATE a placeholder session, which the
        // student's own start then refused with ACTIVE_ASSESSMENT_SESSION_EXISTS
        // — so a student the instructor had already marked present could never
        // start the exam. Attendance must not create sessions.
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(Optional.empty());
        when(attendanceRepository.save(any(AssessmentAttendance.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(proctoringSessionRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByStartedAtDesc(
                        ASSESSMENT_ID, STUDENT_ID))
                .thenReturn(Optional.empty());

        MarkAttendanceRequest req = MarkAttendanceRequest.builder()
                .entries(List.of(MarkAttendanceRequest.Entry.builder()
                        .bookingId(BOOKING_ID).status("PRESENT").build()))
                .build();

        service.markAttendance(ASSESSMENT_ID, req, INSTRUCTOR_EMAIL);

        verify(proctoringSessionRepository, never()).save(any(ProctoringSession.class));
    }

    // ─── History guard ─────────────────────────────────────────

    @Test
    void attendanceForAnEndedSessionCanNoLongerBeFlipped() {
        // The seat was marked PRESENT and the exam has since ended (terminated). The
        // roll-call row is now part of the record of that exam — flipping it would
        // desynchronise attendance from the attempt, the result and the violation
        // history that all describe the same event.
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID))
                .thenReturn(Optional.of(attendanceWith(AssessmentAttendance.Status.PRESENT)));
        ProctoringSession ended = ProctoringSession.builder()
                .sessionId("sess-ended")
                .status(ProctoringSession.SessionStatus.TERMINATED)
                .build();
        when(proctoringSessionRepository.findByBookingIdAndStatusInOrderByStartedAtDesc(
                        eq(BOOKING_ID), anyList()))
                .thenAnswer(inv -> {
                    List<ProctoringSession.SessionStatus> wanted = inv.getArgument(1);
                    return wanted.contains(ProctoringSession.SessionStatus.TERMINATED)
                            ? List.of(ended) : List.of();
                });

        MarkAttendanceRequest req = MarkAttendanceRequest.builder()
                .entries(List.of(MarkAttendanceRequest.Entry.builder()
                        .bookingId(BOOKING_ID).status("ABSENT").build()))
                .build();

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.markAttendance(ASSESSMENT_ID, req, INSTRUCTOR_EMAIL));

        assertEquals(409, ex.getStatusCode().value());
        // Nothing at all is written: not the row, not the session.
        verify(attendanceRepository, never()).save(any(AssessmentAttendance.class));
        verify(proctoringSessionRepository, never()).save(any(ProctoringSession.class));
    }

    @Test
    void aLiveSessionIsStillMarkable() {
        // The guard must not freeze the roll call while the exam is running: the
        // instructor's PRESENT/ABSENT pendulum on a LIVE seat is unchanged behaviour.
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID))
                .thenReturn(Optional.of(attendanceWith(AssessmentAttendance.Status.PRESENT)));
        ProctoringSession live = ProctoringSession.builder()
                .sessionId("sess-live-2")
                .status(ProctoringSession.SessionStatus.IN_PROGRESS)
                .build();
        when(proctoringSessionRepository.findByBookingIdAndStatusInOrderByStartedAtDesc(
                        eq(BOOKING_ID), anyList()))
                .thenAnswer(inv -> {
                    List<ProctoringSession.SessionStatus> wanted = inv.getArgument(1);
                    // The repository honours the status set it is asked for: a live
                    // session is "started" evidence but never an ENDED one, which is
                    // exactly why the guard lets this mark through.
                    return wanted.contains(ProctoringSession.SessionStatus.IN_PROGRESS)
                            ? List.of(live) : List.of();
                });

        MarkAttendanceRequest req = MarkAttendanceRequest.builder()
                .entries(List.of(MarkAttendanceRequest.Entry.builder()
                        .bookingId(BOOKING_ID).status("ABSENT").build()))
                .build();

        service.markAttendance(ASSESSMENT_ID, req, INSTRUCTOR_EMAIL);

        verify(attendanceRepository).save(any(AssessmentAttendance.class));
        assertEquals(ProctoringSession.SessionStatus.IN_PROGRESS, live.getStatus());
    }

    @Test
    void reattemptForStudentWithEndedHistoricalSessionIsMarkable() {
        // A student who sat the exam in the past and whose previous session was terminated/ended
        // is now booked for a new attempt. The new seat has no ended session or attempt.
        // The history guard must not lock the new seat!
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID))
                .thenReturn(Optional.of(attendanceWith(AssessmentAttendance.Status.ABSENT)));
        // Booking-scoped session lookup returns empty for the new booking
        when(proctoringSessionRepository.findByBookingIdAndStatusInOrderByStartedAtDesc(
                        eq(BOOKING_ID), anyList()))
                .thenReturn(List.of());
        when(attemptRepository.findByBooking_BookingId(BOOKING_ID))
                .thenReturn(List.of());

        MarkAttendanceRequest req = MarkAttendanceRequest.builder()
                .entries(List.of(MarkAttendanceRequest.Entry.builder()
                        .bookingId(BOOKING_ID).status("PRESENT").build()))
                .build();

        // The instructor marks the student PRESENT for their reattempt: must NOT throw 409
        InstructorAttendanceResponse res = service.markAttendance(ASSESSMENT_ID, req, INSTRUCTOR_EMAIL);
        assertNotNull(res);

        verify(attendanceRepository, org.mockito.Mockito.atLeastOnce()).save(any(AssessmentAttendance.class));
    }

    @Test
    void endedAttemptForBookingBlocksAttendanceFlip() {
        // An attempt bound to this booking reached COMPLETED even before/without a proctoring session check.
        // The seat must be protected by the history guard.
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID))
                .thenReturn(Optional.of(attendanceWith(AssessmentAttendance.Status.PRESENT)));
        AssessmentAttempt completedAttempt = AssessmentAttempt.builder()
                .attemptId(101L)
                .status(AssessmentAttempt.AttemptStatus.COMPLETED)
                .build();
        when(attemptRepository.findByBooking_BookingId(BOOKING_ID))
                .thenReturn(List.of(completedAttempt));

        MarkAttendanceRequest req = MarkAttendanceRequest.builder()
                .entries(List.of(MarkAttendanceRequest.Entry.builder()
                        .bookingId(BOOKING_ID).status("ABSENT").build()))
                .build();

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.markAttendance(ASSESSMENT_ID, req, INSTRUCTOR_EMAIL));

        assertEquals(409, ex.getStatusCode().value());
        assertTrue(ex.getReason().contains("Attendance for this seat can no longer be changed"));
        verify(attendanceRepository, never()).save(any(AssessmentAttendance.class));
    }

    // ─── Derived session state on the sheet ───────────────────────

    @Test
    void aWaitingSeatReadsAsAwaitingAttendanceUntilItIsMarked() {
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(Optional.empty());
        when(attendanceRepository.save(any(AssessmentAttendance.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        InstructorAttendanceResponse.Row row = service.getAttendanceForAssessment(ASSESSMENT_ID, INSTRUCTOR_EMAIL)
                .getRows().get(0);

        assertEquals("AWAITING_ATTENDANCE", row.getSessionState());
        assertNull(row.getConnectionState());
    }

    @Test
    void aRunningSeatReportsTheSameStateTheLiveMonitorShows() {
        when(attendanceRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(Optional.empty());
        when(attendanceRepository.save(any(AssessmentAttendance.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        ProctoringSession live = ProctoringSession.builder()
                .sessionId("sess-live-3")
                .status(ProctoringSession.SessionStatus.IN_PROGRESS)
                .build();
        when(proctoringSessionRepository.findByBookingIdOrderByStartedAtDesc(
                        BOOKING_ID))
                .thenReturn(List.of(live));
        when(proctoringSessionRepository.findByBookingIdAndStatusInOrderByStartedAtDesc(
                        eq(BOOKING_ID), anyList()))
                .thenAnswer(inv -> {
                    List<ProctoringSession.SessionStatus> wanted = inv.getArgument(1);
                    return wanted.contains(ProctoringSession.SessionStatus.IN_PROGRESS)
                            ? List.of(live) : List.of();
                });

        InstructorAttendanceResponse.Row row = service.getAttendanceForAssessment(ASSESSMENT_ID, INSTRUCTOR_EMAIL)
                .getRows().get(0);

        assertEquals("IN_PROGRESS", row.getSessionState());
        assertEquals("CONNECTED", row.getConnectionState());
        assertTrue(row.getSessionStarted(), "a running session still flags the seat as started");
    }
}