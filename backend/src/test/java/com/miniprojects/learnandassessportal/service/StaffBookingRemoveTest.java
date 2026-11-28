package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.CourseLevel;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotRepository;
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
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Staff-side booking removal (Slot Booked Students → Remove).
 *
 * <p>Pins the two lifecycle rules the roster depends on:</p>
 * <ul>
 *   <li>a history-free removal reconciles the student's level afterwards, exactly
 *   like the cancel path — otherwise level_progress strands on BOOKED with no
 *   booking row behind it and the student can never re-book;</li>
 *   <li>a removal refused for assessment history writes nothing (no delete, no
 *   reconcile, no seat recompute side effects beyond the refusal).</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StaffBookingRemoveTest {

    private static final Long ASSESSMENT_ID = 6098L;
    private static final Long BOOKING_ID = 99901L;
    private static final Integer STUDENT_ID = 7211;
    private static final Long LEVEL_ID = 11090L;
    private static final Long SLOT_ID = 9118L;

    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private BookingSlotRepository slotRepository;
    @Mock private LevelProgressionService levelProgressionService;
    @Mock private AuthorizationPolicyService authorizationPolicyService;
    @Mock private org.springframework.beans.factory.ObjectProvider<TransactionTemplate> transactionTemplateProvider;
    @Mock private PlatformTransactionManager transactionManager;
    @Mock private UserRepository userRepository;
    @Mock private AuditLogService auditLogService;
    @Mock private AssessmentSubmissionRepository submissionRepository;
    @Mock private AssessmentResultRepository resultRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.AssessmentAttendanceRepository attendanceRepository;
    @Mock private NotificationService notificationService;

    @InjectMocks private BookingEngine service;

    private StudentBooking booking;

    @BeforeEach
    void setUp() {
        TransactionTemplate template = mock(TransactionTemplate.class);
        lenient().when(template.getTransactionManager()).thenReturn(transactionManager);
        lenient().when(transactionTemplateProvider.getObject()).thenReturn(template);
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        lenient().doAnswer(inv -> null).when(transactionManager).commit(any(TransactionStatus.class));

        User student = User.builder().userId(STUDENT_ID).email("s@example.com")
                .role(User.Role.STUDENT).build();
        Assessment assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Final").build();
        CourseLevel level = CourseLevel.builder().levelId(LEVEL_ID).build();
        BookingSlot slot = BookingSlot.builder().slotId(SLOT_ID)
                .status(BookingSlot.SlotStatus.ACTIVE).bookedCount(1).build();
        booking = StudentBooking.builder().bookingId(BOOKING_ID).assessment(assessment)
                .student(student).slot(slot).level(level)
                .status(StudentBooking.BookingStatus.BOOKED).build();

        lenient().when(studentBookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        lenient().when(slotRepository.findById(SLOT_ID)).thenReturn(Optional.of(slot));
        lenient().when(studentBookingRepository.countBySlot_SlotIdAndStatusIn(anyLong(), any()))
                .thenReturn(0L);
    }

    @Test
    void removeReconcilesLevelSoStudentCanRebook() {
        // History-free seat: no attempt rows at all → remove proceeds, nothing to refund.
        when(attemptRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(java.util.List.of());

        Map<String, Object> res = service.removeBookingByStaff(ASSESSMENT_ID, BOOKING_ID, "owner@example.com");

        assertEquals("REMOVED", res.get("action"));
        assertEquals(Boolean.FALSE, res.get("cycleRefunded"),
                "a booking that never registered an attempt has no cycle seat to give back");
        verify(studentBookingRepository).delete(booking);
        // The level roll-back the cancel path performs must also run here.
        verify(levelProgressionService).reconcileBookedAssessmentStatus(STUDENT_ID, LEVEL_ID);
        // The removal itself must be audited (actor, action, before/after state).
        verify(auditLogService).logEvent(
                org.mockito.ArgumentMatchers.eq("owner@example.com"),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.eq("STUDENT_BOOKING"),
                org.mockito.ArgumentMatchers.eq(String.valueOf(BOOKING_ID)),
                org.mockito.ArgumentMatchers.eq("BOOKING_REMOVED"),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void removeRefusesWhenAttemptsExistAndWritesNothing() {
        // The seat carries exam history — a COMPLETED attempt is not a placeholder, so
        // the removal must be refused in favour of the soft cancel (row kept as history).
        AssessmentAttempt sat = AssessmentAttempt.builder()
                .attemptId(50001L)
                .assessment(booking.getAssessment())
                .student(booking.getStudent())
                .booking(booking)
                .attemptCycle(1)
                .status(AssessmentAttempt.AttemptStatus.COMPLETED)
                .build();
        when(attemptRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(java.util.List.of(sat));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.removeBookingByStaff(ASSESSMENT_ID, BOOKING_ID, "owner@example.com"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertEquals(true, ex.getReason() != null && ex.getReason().contains("cancel it instead of removing it"),
                "the refusal must point staff at the history-preserving cancel path, saw: " + ex.getReason());
        verify(studentBookingRepository, never()).delete(any(StudentBooking.class));
        verify(attemptRepository, never()).delete(any(AssessmentAttempt.class));
        verify(levelProgressionService, never()).reconcileBookedAssessmentStatus(any(), anyLong());
        verify(auditLogService, never()).logEvent(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    /**
     * A pristine placeholder attempt (created at book time, never started) is the one
     * shape remove may delete — and because that attempt represents a consumed per-cycle
     * seat, the cycle counters must be given back too, or the student's attempt budget
     * would stay spent on rows that no longer exist.
     */
    @Test
    void removeDeletesThePlaceholderAttemptAndRefundsTheCycleSeat() {
        AssessmentAttempt placeholder = AssessmentAttempt.builder()
                .attemptId(50002L)
                .assessment(booking.getAssessment())
                .student(booking.getStudent())
                .booking(booking)
                .attemptCycle(2)
                .status(AssessmentAttempt.AttemptStatus.CREATED)
                .build();
        when(attemptRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(java.util.List.of(placeholder));
        when(submissionRepository.existsByAttempt_AttemptId(50002L)).thenReturn(false);
        when(resultRepository.existsByAttempt_AttemptId(50002L)).thenReturn(false);
        when(attemptRepository.existsByParentAttempt_AttemptId(50002L)).thenReturn(false);
        when(levelProgressionService.refundAssessmentAttempt(STUDENT_ID, LEVEL_ID, 2)).thenReturn(true);

        Map<String, Object> res = service.removeBookingByStaff(ASSESSMENT_ID, BOOKING_ID, "owner@example.com");

        assertEquals("REMOVED", res.get("action"));
        assertEquals(Boolean.TRUE, res.get("cycleRefunded"),
                "a never-started placeholder must return its cycle seat on removal");
        verify(attemptRepository).delete(placeholder);
        verify(studentBookingRepository).delete(booking);
        verify(levelProgressionService).refundAssessmentAttempt(STUDENT_ID, LEVEL_ID, 2);
    }
}
