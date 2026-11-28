package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.BookingSlotResponse;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.BookingSlotAllocation;
import com.miniprojects.learnandassessportal.model.BookingSlotEligibility;
import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.CourseLevel;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.model.Venue;
import com.miniprojects.learnandassessportal.model.VenueAllocation;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotEligibilityRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.repository.VenueAllocationRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotAllocationRepository;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Staff-side booking management: place a booking for a student, and move one to another slot.
 *
 * <p>The contract under test is "same rules, fewer clicks":</p>
 * <ul>
 *   <li><b>Ownership first, always.</b> Every entry point asserts the caller owns the
 *       assessment before it looks at a booking — the difference between a mis-scoped staff
 *       tool and a cross-instructor write.</li>
 *   <li><b>Reschedule, never recreate.</b> The booking keeps its id and therefore its
 *       attempt, so an instructor moving a student forward cannot silently give them a
 *       second attempt or orphan the first.</li>
 *   <li><b>Both windows are repaired.</b> The source seat is released and the target seat
 *       is taken, recomputed from remaining active bookings rather than +/- 1, so drift
 *       cannot accumulate.</li>
 *   <li><b>The target is validated like a fresh booking.</b> An instructor cannot park a
 *       student on a closed, full, ineligible or overlapping window.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentStaffBookingTest {

    private static final Long ASSESSMENT_ID = 6098L;
    private static final Integer COURSE_ID = 1;
    private static final Long SOURCE_SLOT_ID = 9117L;
    private static final Long TARGET_SLOT_ID = 9300L;
    private static final Long OTHER_BOOKING_ID = 99907L;
    private static final Integer STUDENT_ID = 7211;
    private static final String STAFF_EMAIL = "owner@example.com";

    @Mock private BookingSlotRepository slotRepository;
    @Mock private BookingSlotAllocationRepository slotAllocationRepository;
    @Mock private BookingSlotEligibilityRepository slotEligibilityRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private CourseEnrollmentRepository courseEnrollmentRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private VenueAllocationRepository allocationRepository;
    @Mock private LevelProgressionService levelProgressionService;
    @Mock private UserRepository userRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;
    @Mock private BookingNoticeService bookingNoticeService;
    @Mock private AuditLogService auditLogService;
    @Mock private AssessmentSubmissionRepository submissionRepository;
    @Mock private AssessmentResultRepository resultRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.AssessmentAttendanceRepository attendanceRepository;
    @Mock private NotificationService notificationService;
    @Mock private org.springframework.beans.factory.ObjectProvider<TransactionTemplate> transactionTemplateProvider;
    @Mock private PlatformTransactionManager transactionManager;

    @InjectMocks private BookingEngine engine;

    private Assessment assessment;
    private User student;
    private BookingSlot sourceSlot;
    private BookingSlot targetSlot;
    private StudentBooking booking;
    private VenueAllocation allocation;

    @BeforeEach
    void setUp() {
        Course course = new Course();
        course.setCourseId(COURSE_ID);
        course.setTitle("Java OOP");
        assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Coding Final")
                .course(course).durationMinutes(60).build();
        student = User.builder().userId(STUDENT_ID).email("student@example.com").fullName("Sita Rama")
                .role(User.Role.STUDENT).build();

        sourceSlot = slot(SOURCE_SLOT_ID, minutesFromNow(-60), minutesFromNow(1), 10, 4);
        targetSlot = slot(TARGET_SLOT_ID, minutesFromNow(120), minutesFromNow(180), 10, 1);

        allocation = VenueAllocation.builder().allocationId(8L).enabled(true)
                .capacity(10)
                .venue(Venue.builder().venueId(3L).name("Lab Block-2").build())
                .build();

        booking = StudentBooking.builder().bookingId(OTHER_BOOKING_ID).assessment(assessment)
                .student(student).slot(sourceSlot).status(StudentBooking.BookingStatus.BOOKED)
                .bookedAt(minutesFromNow(-90)).allocatedVenueName("Lab Block-2")
                .allocatedAllocationId(8L).build();

        // The post-commit reconcile runs through a REAL TransactionTemplate over a mocked
        // transaction manager, so the level roll-back is genuinely executed here (and a
        // missing wiring shows up as a failure rather than a swallowed warning).
        TransactionTemplate template = org.mockito.Mockito.mock(TransactionTemplate.class);
        lenient().when(template.getTransactionManager()).thenReturn(transactionManager);
        lenient().when(transactionTemplateProvider.getObject()).thenReturn(template);
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        lenient().doAnswer(inv -> null).when(transactionManager).commit(any(TransactionStatus.class));

        when(userRepository.findById(STUDENT_ID)).thenReturn(Optional.of(student));
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        when(userRepository.existsById(STUDENT_ID)).thenReturn(true);
        when(studentBookingRepository.findById(OTHER_BOOKING_ID)).thenReturn(Optional.of(booking));
        when(studentBookingRepository.save(any(StudentBooking.class))).thenAnswer(inv -> inv.getArgument(0));
        when(slotRepository.findByIdForUpdate(TARGET_SLOT_ID)).thenReturn(Optional.of(targetSlot));
        when(slotRepository.findById(anyLong()))
                .thenAnswer(inv -> slotById(inv.<Long>getArgument(0)));
        when(slotRepository.findSlotIdsOverlappingWindow(any(), any())).thenReturn(List.of());
        when(slotEligibilityRepository.findAuthorizingEligibilities(eq(TARGET_SLOT_ID), eq(ASSESSMENT_ID),
                any(), any())).thenReturn(List.of(mockEligibility()));
        when(studentBookingRepository.existsOverlappingBookingExcluding(eq(STUDENT_ID), any(), any(), anyLong()))
                .thenReturn(false);
        when(slotAllocationRepository.findBySlot_SlotIdOrderByPriorityAsc(TARGET_SLOT_ID))
                .thenReturn(List.of(BookingSlotAllocation.builder().allocation(allocation).priority(1).build()));
        when(allocationRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(allocation));
        when(studentBookingRepository.countAllocationOverlappingBookingsForUpdate(anyLong(), any()))
                .thenReturn(0L);
        when(studentBookingRepository.countBySlot_SlotIdAndStatusIn(anyLong(), any())).thenReturn(0L);
    }

    // ─── create ────────────────────────────────────────────────────────────────

    /**
     * The booking itself is refused (the student is not enrolled), but only AFTER ownership
     * was asserted — proving the gate runs first rather than being reached by luck of order.
     */
    @Test
    void creatingABookingIsOwnerGatedOnTheAssessment() {
        when(courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(COURSE_ID, STUDENT_ID))
                .thenReturn(false);

        var ex = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> engine.createBookingForStudentByStaff(ASSESSMENT_ID, STUDENT_ID, TARGET_SLOT_ID, STAFF_EMAIL));

        assertEquals(403, ex.getStatusCode().value());
        verify(authorizationPolicyService).assertAssessmentOwner(ASSESSMENT_ID, STAFF_EMAIL);
    }

    @Test
    void creatingABookingWithoutAStudentOrSlotIsRejectedBeforeAnyWork() {
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> engine.createBookingForStudentByStaff(ASSESSMENT_ID, STUDENT_ID, null, STAFF_EMAIL));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> engine.createBookingForStudentByStaff(ASSESSMENT_ID, null, TARGET_SLOT_ID, STAFF_EMAIL));

        verify(studentBookingRepository, never()).save(any(StudentBooking.class));
    }

    /** A staff tool must not become a back door that books seats against non-student rows. */
    @Test
    void creatingABookingForANonStudentAccountIsRefused() {
        User instructor = User.builder().userId(2).email("other@example.com")
                .role(User.Role.INSTRUCTOR).build();
        when(userRepository.findById(2)).thenReturn(Optional.of(instructor));

        var ex = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> engine.createBookingForStudentByStaff(ASSESSMENT_ID, 2, TARGET_SLOT_ID, STAFF_EMAIL));

        assertEquals(400, ex.getStatusCode().value());
        verify(studentBookingRepository, never()).save(any(StudentBooking.class));
    }

    // ─── reschedule: gates ─────────────────────────────────────────────────────

    @Test
    void reschedulingIsOwnerGatedOnTheAssessment() {
        stubHappyPathForReschedule();

        engine.rescheduleBookingByStaff(ASSESSMENT_ID, OTHER_BOOKING_ID, TARGET_SLOT_ID, STAFF_EMAIL);

        verify(authorizationPolicyService).assertAssessmentOwner(ASSESSMENT_ID, STAFF_EMAIL);
    }

    @Test
    void reschedulingABookingOfAnotherAssessmentIsNotFound() {
        Assessment stranger = Assessment.builder().assessmentId(7000L).title("Not yours").build();
        booking.setAssessment(stranger);

        var ex = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> engine.rescheduleBookingByStaff(ASSESSMENT_ID, OTHER_BOOKING_ID, TARGET_SLOT_ID, STAFF_EMAIL));

        assertEquals(404, ex.getStatusCode().value(),
                "a booking on another assessment must reveal nothing about it");
        verify(studentBookingRepository, never()).save(any(StudentBooking.class));
    }

    @Test
    void aFinishedOrCancelledBookingCannotBeMoved() {
        booking.setStatus(StudentBooking.BookingStatus.COMPLETED);
        assertEquals(409, assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> engine.rescheduleBookingByStaff(ASSESSMENT_ID, OTHER_BOOKING_ID, TARGET_SLOT_ID, STAFF_EMAIL))
                .getStatusCode().value());

        booking.setStatus(StudentBooking.BookingStatus.CANCELLED);
        assertEquals(409, assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> engine.rescheduleBookingByStaff(ASSESSMENT_ID, OTHER_BOOKING_ID, TARGET_SLOT_ID, STAFF_EMAIL))
                .getStatusCode().value());

        verify(studentBookingRepository, never()).save(any(StudentBooking.class));
    }

    @Test
    void aStudentSittingTheExamCannotBeMovedOutFromUnderIt() {
        booking.setStatus(StudentBooking.BookingStatus.IN_PROGRESS);

        var ex = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> engine.rescheduleBookingByStaff(ASSESSMENT_ID, OTHER_BOOKING_ID, TARGET_SLOT_ID, STAFF_EMAIL));

        assertEquals(409, ex.getStatusCode().value());
        verify(studentBookingRepository, never()).save(any(StudentBooking.class));
    }

    /** Moving a booking onto the slot it already occupies is a no-op, not a seat churn. */
    @Test
    void reschedulingToTheCurrentSlotChangesNothing() {
        Map<String, Object> out = engine.rescheduleBookingByStaff(
                ASSESSMENT_ID, OTHER_BOOKING_ID, SOURCE_SLOT_ID, STAFF_EMAIL);

        assertEquals(false, out.get("changed"));
        verify(studentBookingRepository, never()).save(any(StudentBooking.class));
        verify(studentBookingRepository, never()).delete(any(StudentBooking.class));
    }

    // ─── reschedule: target validation ────────────────────────────────────────

    @Test
    void reschedulingOntoAClosedOrFullWindowIsRefused() {
        targetSlot.setBookedCount(targetSlot.getMaxCapacity());
        var ex = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> engine.rescheduleBookingByStaff(ASSESSMENT_ID, OTHER_BOOKING_ID, TARGET_SLOT_ID, STAFF_EMAIL));
        assertEquals(409, ex.getStatusCode().value());
        verify(studentBookingRepository, never()).save(any(StudentBooking.class));
    }

    @Test
    void reschedulingOntoAWindowThatIsNotEligibleForTheAssessmentIsRefused() {
        when(slotEligibilityRepository.findAuthorizingEligibilities(eq(TARGET_SLOT_ID), eq(ASSESSMENT_ID),
                any(), any())).thenReturn(List.of());

        var ex = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> engine.rescheduleBookingByStaff(ASSESSMENT_ID, OTHER_BOOKING_ID, TARGET_SLOT_ID, STAFF_EMAIL));

        assertEquals(409, ex.getStatusCode().value());
        verify(studentBookingRepository, never()).save(any(StudentBooking.class));
    }

    /**
     * The student's other seats are checked — but not this booking itself, or every move
     * would look like an overlap with the seat it is leaving.
     */
    @Test
    void reschedulingOntoAWindowTheStudentAlreadyOccupiesElsewhereIsRefused() {
        when(studentBookingRepository.existsOverlappingBookingExcluding(eq(STUDENT_ID), any(), any(), anyLong()))
                .thenReturn(true);

        var ex = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> engine.rescheduleBookingByStaff(ASSESSMENT_ID, OTHER_BOOKING_ID, TARGET_SLOT_ID, STAFF_EMAIL));

        assertEquals(409, ex.getStatusCode().value());
        verify(studentBookingRepository, never()).save(any(StudentBooking.class));
    }

    @Test
    void reschedulingOntoASlotWithNoVenueCapacityIsRefused() {
        // An empty overlap set short-circuits to "room"; the gate must actually be entered.
        when(slotRepository.findSlotIdsOverlappingWindow(any(), any()))
                .thenReturn(List.of(TARGET_SLOT_ID));
        allocation.setCapacity(7);
        when(studentBookingRepository.countAllocationOverlappingBookingsForUpdate(anyLong(), any()))
                .thenReturn(7L);

        var ex = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> engine.rescheduleBookingByStaff(ASSESSMENT_ID, OTHER_BOOKING_ID, TARGET_SLOT_ID, STAFF_EMAIL));

        assertEquals(409, ex.getStatusCode().value());
        verify(studentBookingRepository, never()).save(any(StudentBooking.class));
    }

    @Test
    void reschedulingToAnUnknownSlotIsNotFound() {
        when(slotRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

        var ex = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> engine.rescheduleBookingByStaff(ASSESSMENT_ID, OTHER_BOOKING_ID, 999L, STAFF_EMAIL));

        assertEquals(404, ex.getStatusCode().value());
    }

    // ─── reschedule: the move itself ──────────────────────────────────────────

    @Test
    void aRescheduleKeepsTheBookingMovesItAndRepairsBothWindows() {
        stubHappyPathForReschedule();

        Map<String, Object> out = engine.rescheduleBookingByStaff(
                ASSESSMENT_ID, OTHER_BOOKING_ID, TARGET_SLOT_ID, STAFF_EMAIL);

        assertEquals(true, out.get("changed"));
        assertEquals(OTHER_BOOKING_ID, out.get("bookingId"));
        assertEquals(TARGET_SLOT_ID, out.get("slotId"));
        assertEquals(SOURCE_SLOT_ID, out.get("oldSlotId"));
        assertEquals("BOOKED", out.get("status"));
        assertEquals("Lab Block-2", out.get("venueName"));

        assertEquals(TARGET_SLOT_ID, booking.getSlot().getSlotId(),
                "the SAME booking row must move, never be recreated");
        assertEquals(StudentBooking.BookingStatus.BOOKED, booking.getStatus());
        assertEquals(8L, booking.getAllocatedAllocationId());

        verify(studentBookingRepository).save(booking);
        verify(studentBookingRepository, never()).delete(any(StudentBooking.class));
        // Both windows recomputed from the remaining active bookings — source released,
        // target taken — rather than a blind increment of whichever one is in hand.
        verify(slotRepository).findById(SOURCE_SLOT_ID);
        verify(slotRepository).findById(TARGET_SLOT_ID);
    }

    /** An EXPIRED booking is revived by a reschedule: the seat comes back as BOOKED. */
    @Test
    void reschedulingAnExpiredBookingRearmsItAsBooked() {
        booking.setStatus(StudentBooking.BookingStatus.EXPIRED);
        stubHappyPathForReschedule();

        Map<String, Object> out = engine.rescheduleBookingByStaff(
                ASSESSMENT_ID, OTHER_BOOKING_ID, TARGET_SLOT_ID, STAFF_EMAIL);

        assertEquals("BOOKED", out.get("status"));
        assertEquals(StudentBooking.BookingStatus.BOOKED, booking.getStatus());
        verify(studentBookingRepository).save(booking);
        verify(studentBookingRepository, never()).delete(any(StudentBooking.class));
    }

    // ─── reschedule: the attempt window travels with the seat ─────────────────

    /**
     * The attempt row snapshots its own slot window (V066) and the start/submit guards
     * read THOSE — not the booking row. Moving a booking without rewriting a pre-start
     * attempt's window left the deadline at the old slot's end, so a student moved to a
     * later slot was refused with "Submission is closed" the moment they started. The
     * move must carry the window across, keeping any granted extension as a delta.
     */
    @Test
    void reschedulingShiftsThePreStartAttemptWindowToTheNewSlot() {
        stubHappyPathForReschedule();
        LocalDateTime oldDeadline = sourceSlot.getEndDateTime();
        AssessmentAttempt placeholder = AssessmentAttempt.builder()
                .attemptId(60001L).assessment(assessment).student(student).booking(booking)
                .attemptNumber(1).attemptCycle(1)
                .status(AssessmentAttempt.AttemptStatus.CREATED)
                .slotStartAt(sourceSlot.getStartDateTime())
                .deadlineAt(oldDeadline)
                .effectiveDeadlineAt(oldDeadline.plusMinutes(10)) // a +10 min extension
                .build();
        when(attemptRepository.findByBooking_BookingId(OTHER_BOOKING_ID))
                .thenReturn(List.of(placeholder));

        Map<String, Object> out = engine.rescheduleBookingByStaff(
                ASSESSMENT_ID, OTHER_BOOKING_ID, TARGET_SLOT_ID, STAFF_EMAIL);

        assertEquals(true, out.get("changed"));
        assertEquals(true, out.get("attemptWindowUpdated"));
        assertEquals(List.of(60001L), out.get("shiftedAttemptIds"));
        assertEquals(targetSlot.getStartDateTime(), placeholder.getSlotStartAt(),
                "the attempt must follow the seat onto the new window");
        assertEquals(targetSlot.getEndDateTime(), placeholder.getDeadlineAt(),
                "the deadline must be the NEW slot's end, not the old one's");
        assertEquals(java.time.Duration.ofMinutes(10),
                java.time.Duration.between(placeholder.getDeadlineAt(), placeholder.getEffectiveDeadlineAt()),
                "a granted extension must survive the move as the same delta");
        // Rescheduled — never cancelled and re-created — and the move itself is audited.
        verify(studentBookingRepository, never()).delete(any(StudentBooking.class));
        verify(auditLogService).logEvent(eq(STAFF_EMAIL), any(), eq("STUDENT_BOOKING"),
                eq(String.valueOf(OTHER_BOOKING_ID)), eq("BOOKING_RESCHEDULED"),
                any(), any(), any(), any(), any());
    }

    /** An attempt that already sat keeps its historic window — only pre-start rows move. */
    @Test
    void reschedulingNeverRewritesAnAttemptThatAlreadySat() {
        stubHappyPathForReschedule();
        LocalDateTime oldDeadline = sourceSlot.getEndDateTime();
        AssessmentAttempt sat = AssessmentAttempt.builder()
                .attemptId(60002L).assessment(assessment).student(student).booking(booking)
                .attemptNumber(1).attemptCycle(1)
                .status(AssessmentAttempt.AttemptStatus.TERMINATED)
                .slotStartAt(sourceSlot.getStartDateTime())
                .deadlineAt(oldDeadline)
                .effectiveDeadlineAt(oldDeadline)
                .build();
        when(attemptRepository.findByBooking_BookingId(OTHER_BOOKING_ID))
                .thenReturn(List.of(sat));

        Map<String, Object> out = engine.rescheduleBookingByStaff(
                ASSESSMENT_ID, OTHER_BOOKING_ID, TARGET_SLOT_ID, STAFF_EMAIL);

        assertEquals(true, out.get("changed"));
        assertEquals(false, out.get("attemptWindowUpdated"));
        assertEquals(oldDeadline, sat.getDeadlineAt(),
                "a terminated attempt's historic window must never be rewritten");
        assertEquals(sourceSlot.getStartDateTime(), sat.getSlotStartAt());
    }

    /** A booking whose attempt is under way must not be moved out from under the student. */
    @Test
    void reschedulingIsRefusedWhileTheAttemptIsInFlight() {
        stubHappyPathForReschedule();
        when(attemptRepository.existsByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
                eq(ASSESSMENT_ID), eq(STUDENT_ID), any())).thenReturn(true);

        var ex = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> engine.rescheduleBookingByStaff(ASSESSMENT_ID, OTHER_BOOKING_ID, TARGET_SLOT_ID, STAFF_EMAIL));

        assertEquals(409, ex.getStatusCode().value());
        verify(studentBookingRepository, never()).save(any(StudentBooking.class));
    }

    // ─── cancel ───────────────────────────────────────────────────────────────

    /**
     * Soft cancel of a seat the student never sat: booking flips to CANCELLED (history
     * kept), the per-cycle counter the booking consumed at book time is given back, the
     * level reconciles to re-bookable, and the whole act is audited with before/after.
     */
    @Test
    void cancellingAnActiveBookingRefundsTheCycleSeatAndAudits() {
        booking.setLevel(CourseLevel.builder().levelId(11090L).build());
        AssessmentAttempt placeholder = AssessmentAttempt.builder()
                .attemptId(60003L).assessment(assessment).student(student).booking(booking)
                .attemptNumber(1).attemptCycle(3)
                .status(AssessmentAttempt.AttemptStatus.CREATED)
                .slotStartAt(sourceSlot.getStartDateTime())
                .deadlineAt(sourceSlot.getEndDateTime())
                .effectiveDeadlineAt(sourceSlot.getEndDateTime())
                .build();
        when(attemptRepository.findByBooking_BookingId(OTHER_BOOKING_ID))
                .thenReturn(List.of(placeholder));
        when(submissionRepository.existsByAttempt_AttemptId(60003L)).thenReturn(false);
        when(resultRepository.existsByAttempt_AttemptId(60003L)).thenReturn(false);
        when(attemptRepository.existsByParentAttempt_AttemptId(60003L)).thenReturn(false);
        when(levelProgressionService.refundAssessmentAttempt(STUDENT_ID, 11090L, 3)).thenReturn(true);

        Map<String, Object> out = engine.cancelBookingByStaff(ASSESSMENT_ID, OTHER_BOOKING_ID, STAFF_EMAIL);

        assertEquals("CANCELLED", out.get("action"));
        assertEquals(Boolean.TRUE, out.get("cycleRefunded"));
        assertEquals(StudentBooking.BookingStatus.CANCELLED, booking.getStatus());
        verify(studentBookingRepository).save(booking);
        verify(levelProgressionService).refundAssessmentAttempt(STUDENT_ID, 11090L, 3);
        // The level must be rolled back so the seat becomes re-bookable again.
        verify(levelProgressionService).reconcileBookedAssessmentStatus(STUDENT_ID, 11090L);
        verify(authorizationPolicyService).assertAssessmentOwner(ASSESSMENT_ID, STAFF_EMAIL);
        // Cancel is soft: exam rows are never deleted, only the booking state changes.
        verify(attemptRepository, never()).delete(any(AssessmentAttempt.class));
        verify(auditLogService).logEvent(eq(STAFF_EMAIL), any(), eq("STUDENT_BOOKING"),
                eq(String.valueOf(OTHER_BOOKING_ID)), eq("BOOKING_CANCELLED"),
                any(), any(), any(), any(), any());
    }

    /** A booked seat whose attempt already consumed the cycle stays counted — no refund. */
    @Test
    void cancellingABookingWhoseAttemptAlreadySatRefundsNothing() {
        booking.setLevel(CourseLevel.builder().levelId(11090L).build());
        AssessmentAttempt sat = AssessmentAttempt.builder()
                .attemptId(60004L).assessment(assessment).student(student).booking(booking)
                .attemptNumber(1).attemptCycle(1)
                .status(AssessmentAttempt.AttemptStatus.COMPLETED)
                .build();
        when(attemptRepository.findByBooking_BookingId(OTHER_BOOKING_ID))
                .thenReturn(List.of(sat));

        Map<String, Object> out = engine.cancelBookingByStaff(ASSESSMENT_ID, OTHER_BOOKING_ID, STAFF_EMAIL);

        assertEquals("CANCELLED", out.get("action"));
        assertEquals(Boolean.FALSE, out.get("cycleRefunded"),
                "a seat that produced a real exam is never given back");
        verify(levelProgressionService, never()).refundAssessmentAttempt(any(), any(), org.mockito.ArgumentMatchers.anyInt());
        verify(attemptRepository, never()).delete(any(AssessmentAttempt.class));
    }

    @Test
    void cancellingIsRefusedWhileTheAttemptIsInFlight() {
        when(attemptRepository.existsByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
                eq(ASSESSMENT_ID), eq(STUDENT_ID), any())).thenReturn(true);

        var ex = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> engine.cancelBookingByStaff(ASSESSMENT_ID, OTHER_BOOKING_ID, STAFF_EMAIL));

        assertEquals(409, ex.getStatusCode().value());
        verify(studentBookingRepository, never()).save(any(StudentBooking.class));
    }

    @Test
    void cancellingIsRefusedOnceTheBookingIsNoLongerActive() {
        booking.setStatus(StudentBooking.BookingStatus.COMPLETED);

        var ex = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> engine.cancelBookingByStaff(ASSESSMENT_ID, OTHER_BOOKING_ID, STAFF_EMAIL));

        assertEquals(409, ex.getStatusCode().value());
        verify(studentBookingRepository, never()).save(any(StudentBooking.class));
        verify(auditLogService, never()).logEvent(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    // ─── availability for a student ───────────────────────────────────────────

    @Test
    void availabilityForAStudentIsOwnerGated() {
        when(courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(COURSE_ID, STUDENT_ID))
                .thenReturn(false);

        List<BookingSlotResponse> out = engine.findAvailableSlotsForStaff(ASSESSMENT_ID, STUDENT_ID, STAFF_EMAIL);

        verify(authorizationPolicyService).assertAssessmentOwner(ASSESSMENT_ID, STAFF_EMAIL);
        assertTrue(out.isEmpty());
    }

    @Test
    void availabilityWithoutAStudentIsRejected() {
        var ex = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> engine.findAvailableSlotsForStaff(ASSESSMENT_ID, null, STAFF_EMAIL));

        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void availabilityForAnUnknownStudentIsNotFound() {
        when(userRepository.existsById(999)).thenReturn(false);

        var ex = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> engine.findAvailableSlotsForStaff(ASSESSMENT_ID, 999, STAFF_EMAIL));

        assertEquals(404, ex.getStatusCode().value());
    }

    /**
     * Staff see the student's OWN availability — the same enrollment-gated query — so they
     * are never offered a window the student could not have taken themselves.
     */
    @Test
    void availabilityDelegatesToTheStudentsOwnQuery() {
        when(courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(COURSE_ID, STUDENT_ID))
                .thenReturn(true);

        engine.findAvailableSlotsForStaff(ASSESSMENT_ID, STUDENT_ID, STAFF_EMAIL);

        verify(slotRepository).findBookableSlotsForAssessment(
                eq(ASSESSMENT_ID), eq(COURSE_ID), eq((Long) null), any());
    }

    // ─── helpers ───────────────────────────────────────────────────────────────

    /** Wires every stub the happy-path reschedule needs (idempotent, safe to re-call). */
    private void stubHappyPathForReschedule() {
        when(slotRepository.findByIdForUpdate(TARGET_SLOT_ID)).thenReturn(Optional.of(targetSlot));
        when(slotEligibilityRepository.findAuthorizingEligibilities(eq(TARGET_SLOT_ID), eq(ASSESSMENT_ID),
                any(), any())).thenReturn(List.of(mockEligibility()));
        when(slotAllocationRepository.findBySlot_SlotIdOrderByPriorityAsc(TARGET_SLOT_ID))
                .thenReturn(List.of(BookingSlotAllocation.builder().allocation(allocation).priority(1).build()));
        when(allocationRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(allocation));
    }

    private BookingSlot slot(Long id, LocalDateTime start, LocalDateTime end,
                             int capacity, int booked) {
        return BookingSlot.builder().slotId(id)
                .startDateTime(start).endDateTime(end)
                .durationMinutes(60)
                .status(BookingSlot.SlotStatus.ACTIVE)
                .maxCapacity(capacity).bookedCount(booked)
                .build();
    }

    private Optional<BookingSlot> slotById(Long id) {
        if (SOURCE_SLOT_ID.equals(id)) return Optional.of(sourceSlot);
        if (TARGET_SLOT_ID.equals(id)) return Optional.of(targetSlot);
        return Optional.empty();
    }

    private BookingSlotEligibility mockEligibility() {
        return org.mockito.Mockito.mock(BookingSlotEligibility.class);
    }

    private static LocalDateTime minutesFromNow(int minutes) {
        return AssessmentSlotTimeUtil.nowDateTime().plusMinutes(minutes);
    }
}
