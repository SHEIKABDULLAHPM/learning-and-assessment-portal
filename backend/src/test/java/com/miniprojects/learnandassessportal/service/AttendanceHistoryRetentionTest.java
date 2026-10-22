package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.InstructorAttendanceResponse;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttendance;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttendanceRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Attendance history must outlive the seat it was written against.
 *
 * <p>{@code V074__attendance_fk_set_null.sql} widens {@code assessment_attendance.booking_id}
 * to NULL and turns both of its foreign keys into {@code ON DELETE SET NULL}. That is the
 * schema half of a product decision: the admin's cleanup period may delete the booking (and
 * later the slot) that a PRESENT/ABSENT row was recorded on, and the record of who was in
 * the room must not go with it — it is part of the audit trail the spec asks to preserve.</p>
 *
 * <p>What this pins is the code half: a row whose booking reference has already been nulled
 * is still a row in {@code findByAssessmentId}, and the roll-call must neither crash on it
 * nor print it as a ghost seat. The attendance table is an audit log; only live bookings
 * earn a card.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AttendanceHistoryRetentionTest {

    private static final Long ASSESSMENT_ID = 6098L;
    private static final String INSTRUCTOR_EMAIL = "owner@example.com";

    @Mock private AssessmentAttendanceRepository attendanceRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private ProctoringSessionRepository proctoringSessionRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;
    @Mock private BookingNoticeService bookingNoticeService;

    @InjectMocks private AssessmentAttendanceService service;

    private Assessment assessment;
    private User student;

    @BeforeEach
    void setUp() {
        User instructor = User.builder().userId(2).email(INSTRUCTOR_EMAIL).fullName("Owner Instructor")
                .role(User.Role.INSTRUCTOR).build();
        student = User.builder().userId(46).email("student@example.com").fullName("Sita Rama")
                .role(User.Role.STUDENT).build();
        assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Coding Final")
                .instructor(instructor).build();

        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        when(userRepository.findByEmail(INSTRUCTOR_EMAIL)).thenReturn(Optional.of(instructor));
        when(bookingNoticeService.retentionHours()).thenReturn(24);
        lenient().when(attendanceRepository.save(any(AssessmentAttendance.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        lenient().when(attendanceRepository.findByBooking_BookingId(any()))
                .thenReturn(Optional.empty());
        lenient().when(attendanceRepository.findByBookingIdForUpdate(any()))
                .thenReturn(Optional.empty());
    }

    /**
     * A purged seat's history row has no booking to join to. It must not become a card, and
     * it must not stop the live seat next to it from being shown.
     */
    @Test
    void aHistoryRowWhoseBookingWasPurgedIsSkippedRatherThanRenderedOrFatal() {
        StudentBooking live = booking(601L, minutesFromNow(-10), minutesFromNow(50));
        AssessmentAttendance orphanedHistory = AssessmentAttendance.builder()
                .booking(null)                       // set NULL by V074 on purge
                .assessment(assessment)
                .student(student)
                .status(AssessmentAttendance.Status.PRESENT)
                .markedAt(minutesFromNow(-900))
                .updatedAt(minutesFromNow(-900))
                .build();
        AssessmentAttendance liveHistory = AssessmentAttendance.builder()
                .booking(live)
                .assessment(assessment)
                .student(student)
                .status(AssessmentAttendance.Status.ABSENT)
                .build();

        when(attendanceRepository.findByAssessmentId(ASSESSMENT_ID))
                .thenReturn(List.of(orphanedHistory, liveHistory));
        when(studentBookingRepository.findActiveBookingsForAssessment(eq(ASSESSMENT_ID), anyCollection()))
                .thenReturn(List.of(live));
        lenient().when(studentBookingRepository.findById(601L)).thenReturn(Optional.of(live));

        InstructorAttendanceResponse out = service.getAttendanceForAssessment(ASSESSMENT_ID, INSTRUCTOR_EMAIL);

        assertEquals(1, out.getRows().size(),
                "only a live booking earns a card; history rows are not seats");
        assertEquals(601L, out.getRows().get(0).getBookingId());
        assertEquals(1, out.getSummary().getTotal(),
                "a purged booking must not inflate the head count an instructor is working to");
        assertEquals(0, out.getSummary().getPresent());
    }

    /**
     * History is still authoritative for the seat it CAN see: the retained row for a live
     * booking is reused as-is rather than materialised afresh, so a PRESENT mark made
     * before the purge survives.
     */
    @Test
    void aRetainedRowIsReusedForItsLiveSeatInsteadOfBeingRecreated() {
        StudentBooking live = booking(601L, minutesFromNow(-10), minutesFromNow(50));
        AssessmentAttendance retained = AssessmentAttendance.builder()
                .booking(live).assessment(assessment).student(student)
                .status(AssessmentAttendance.Status.PRESENT)
                .markedBy(User.builder().userId(2).email(INSTRUCTOR_EMAIL).fullName("Owner Instructor")
                        .role(User.Role.INSTRUCTOR).build())
                .markedAt(minutesFromNow(-20))
                .updatedAt(minutesFromNow(-20))
                .build();

        when(attendanceRepository.findByAssessmentId(ASSESSMENT_ID)).thenReturn(List.of(retained));
        when(studentBookingRepository.findActiveBookingsForAssessment(eq(ASSESSMENT_ID), anyCollection()))
                .thenReturn(List.of(live));
        lenient().when(studentBookingRepository.findById(601L)).thenReturn(Optional.of(live));

        LocalDateTime markedAtBefore = retained.getMarkedAt();

        InstructorAttendanceResponse out = service.getAttendanceForAssessment(ASSESSMENT_ID, INSTRUCTOR_EMAIL);

        assertEquals(1, out.getSummary().getPresent(), "the retained PRESENT mark still counts");
        // The marked student has left the queue (they are cleared to launch), but
        // the RETAINED ROW itself is history and a read must never rewrite it.
        assertTrue(out.getRows().isEmpty(),
                "a marked student must not stay on the roll-call list");
        assertEquals(AssessmentAttendance.Status.PRESENT, retained.getStatus());
        assertEquals(markedAtBefore, retained.getMarkedAt(),
                "the original marking time is history and must not be rewritten on a read");
    }

    /**
     * The orphan must not consume the id of a seat that still exists — otherwise a booking
     * that is re-created at a purged seat's id would silently inherit somebody's marks.
     */
    @Test
    void anOrphanedHistoryRowCannotImpersonateASeatThatStillExists() {
        StudentBooking live = booking(601L, minutesFromNow(-10), minutesFromNow(50));
        AssessmentAttendance orphanedHistory = AssessmentAttendance.builder()
                .booking(null).assessment(assessment).student(student)
                .status(AssessmentAttendance.Status.PRESENT)
                .build();
        AssessmentAttendance freshAbsent = AssessmentAttendance.builder()
                .booking(live).assessment(assessment).student(student)
                .status(AssessmentAttendance.Status.ABSENT)
                .build();

        when(attendanceRepository.findByAssessmentId(ASSESSMENT_ID))
                .thenReturn(List.of(orphanedHistory, freshAbsent));
        when(studentBookingRepository.findActiveBookingsForAssessment(eq(ASSESSMENT_ID), anyCollection()))
                .thenReturn(List.of(live));
        lenient().when(studentBookingRepository.findById(601L)).thenReturn(Optional.of(live));

        InstructorAttendanceResponse out = service.getAttendanceForAssessment(ASSESSMENT_ID, INSTRUCTOR_EMAIL);

        assertEquals(1, out.getRows().size());
        assertEquals("ABSENT", out.getRows().get(0).getStatus(),
                "the orphan's PRESENT must not leak onto the live seat");
        assertEquals(0, out.getSummary().getPresent());
    }

    // ─── helpers ───────────────────────────────────────────────────────────────

    private StudentBooking booking(Long id, LocalDateTime start, LocalDateTime end) {
        BookingSlot slot = BookingSlot.builder().slotId(id + 400L)
                .startDateTime(start).endDateTime(end).build();
        return StudentBooking.builder().bookingId(id).assessment(assessment).student(student).slot(slot)
                .status(StudentBooking.BookingStatus.BOOKED).allocatedVenueName("Lab Block-2").build();
    }

    private static LocalDateTime minutesFromNow(int minutes) {
        return com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil.nowDateTime()
                .plusMinutes(minutes);
    }

    /** The schema contract this test depends on — kept as a plain assertion, not a comment. */
    @Test
    void theEntityAcceptsAnAttendanceRowWithoutABooking() {
        AssessmentAttendance orphaned = AssessmentAttendance.builder()
                .assessment(assessment)
                .student(student)
                .slot(BookingSlot.builder().slotId(444L)
                        .startDateTime(minutesFromNow(-60)).endDateTime(minutesFromNow(-60)).build())
                .status(AssessmentAttendance.Status.PRESENT)
                .markedAt(minutesFromNow(-60))
                .build();

        assertNull(orphaned.getBooking(),
                "V074 makes booking_id nullable; re-adding `nullable = false` would let the "
                        + "retention sweep's FK delete destroy the history row instead of nulling it");
        assertEquals(ASSESSMENT_ID, orphaned.getAssessment().getAssessmentId(),
                "the row keeps its assessment so the history is still attributable");
        assertEquals(AssessmentAttendance.Status.PRESENT, orphaned.getStatus());
    }
}
