package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.dto.StartProctoringSessionRequest;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringActionApprovalRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import com.miniprojects.learnandassessportal.service.ai.AiProctoringGateway;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Launch-gate coverage for {@link ProctoringService#startSession}.
 *
 * <p>The student browser hides the Launch button until polling reports
 * {@code PRESENT}, but that is only a courtesy. The check that actually
 * prevents an ABSENT student from opening a proctored session is
 * {@link AssessmentAttendanceService#assertPresentForLaunch(StudentBooking)},
 * called from {@code startSession}. These tests pin that gate and, critically,
 * its <em>position</em> in the method: it must run after the booking lookup
 * (so an unbooked student is told to book) and before the slot-window check
 * (so an ABSENT student is told to wait for roll call, not that their window
 * has ended -- a message they cannot act on).
 *
 * <p>Ordering is asserted behaviourally rather than by reading the source: an
 * ABSENT student in an already-expired slot must get the attendance message,
 * not the window message. A gate placed after the window check would fail that
 * case.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProctoringAttendanceLaunchGateTest {

    private static final Long ASSESSMENT_ID = 6098L;
    private static final Integer STUDENT_USER_ID = 7211;
    private static final String STUDENT_EMAIL = "student0001@test.com";

    @Mock private ProctoringSessionRepository sessionRepository;
    @Mock private ProctoringViolationRepository violationRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private UserRepository userRepository;
    @Spy private ObjectMapper objectMapper = new ObjectMapper();
    @Mock private SimpMessagingTemplate messagingTemplate;
    @Mock private FrameCacheService frameCacheService;
    @Mock private ProctoringActionApprovalRepository actionApprovalRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private ExecutionSchedulerService executionSchedulerService;

    @Mock private AssessmentService assessmentService;
    @Mock private AssessmentAttendanceService assessmentAttendanceService;
    @Mock private AuditLogService auditLogService;
    @Mock private AuthorizationPolicyService authorizationPolicyService;
    @Mock private AiProctoringGateway aiProctoringGateway;
    @Mock private AiCapacityService aiCapacityService;

    @InjectMocks private ProctoringService proctoringService;

    private StartProctoringSessionRequest request;

    @BeforeEach
    void setUp() {
        request = StartProctoringSessionRequest.builder()
                .assessmentId(ASSESSMENT_ID)
                .build();

        User student = User.builder()
                .userId(STUDENT_USER_ID)
                .email(STUDENT_EMAIL)
                .role(User.Role.STUDENT)
                .build();

        Assessment assessment = Assessment.builder()
                .assessmentId(ASSESSMENT_ID)
                .durationMinutes(60)
                .build();

        when(userRepository.findByEmail(STUDENT_EMAIL)).thenReturn(Optional.of(student));
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        when(assessmentService.hasCompletedAttempt(anyLong(), anyInt())).thenReturn(false);
        when(attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(anyLong(), anyInt()))
                .thenReturn(Optional.empty());

    }

    private StudentBooking bookingStartingAt(LocalDateTime slotStart, LocalDateTime slotEnd) {
        BookingSlot slot = BookingSlot.builder()
                .slotId(9106L)
                .startDateTime(slotStart)
                .endDateTime(slotEnd)
                .durationMinutes(60)
                .status(BookingSlot.SlotStatus.ACTIVE)
                .build();

        return StudentBooking.builder()
                .bookingId(9103L)
                .slot(slot)
                .status(StudentBooking.BookingStatus.BOOKED)
                .build();
    }

    /** A slot whose window is open right now, so only the attendance gate can block. */
    private StudentBooking openWindowBooking() {
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        return bookingStartingAt(now.minusMinutes(10), now.plusMinutes(50));
    }

    @Test
    void noActiveBookingIsRejectedBeforeTheAttendanceGate() {
        when(studentBookingRepository.findActiveBooking(STUDENT_USER_ID, ASSESSMENT_ID))
                .thenReturn(List.of());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> proctoringService.startSession(request, STUDENT_EMAIL, "127.0.0.1"));

        assertEquals(403, ex.getStatusCode().value());
        assertTrue(ex.getReason().contains("No active booking"),
                "unbooked students must be told to book, not to wait for roll call, but was: " + ex.getReason());

        // The gate must never run for a student with no booking to be present for.
        verifyNoInteractions(assessmentAttendanceService);
    }

    @Test
    void aBookingWithoutASlotIsRejectedBeforeTheAttendanceGate() {
        StudentBooking booking = StudentBooking.builder()
                .bookingId(9103L)
                .status(StudentBooking.BookingStatus.BOOKED)
                .build();
        when(studentBookingRepository.findActiveBooking(STUDENT_USER_ID, ASSESSMENT_ID))
                .thenReturn(List.of(booking));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> proctoringService.startSession(request, STUDENT_EMAIL, "127.0.0.1"));

        assertEquals(403, ex.getStatusCode().value());
        assertTrue(ex.getReason().contains("Booking slot not found"), ex.getReason());
        verifyNoInteractions(assessmentAttendanceService);
    }

    @Test
    void anAbsentStudentCannotOpenAProctoringSessionInsideTheirOwnBookingWindow() {
        StudentBooking booking = openWindowBooking();
        when(studentBookingRepository.findActiveBooking(STUDENT_USER_ID, ASSESSMENT_ID))
                .thenReturn(List.of(booking));

        doAttendanceAbsent();

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> proctoringService.startSession(request, STUDENT_EMAIL, "127.0.0.1"));

        assertEquals(403, ex.getStatusCode().value());
        verify(assessmentAttendanceService).assertPresentForLaunch(booking);

        // The decisive assertion: no session row was created and nothing downstream
        // of the gate ran. A student who is ABSENT must never reach session
        // creation, however hard they try.
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void theAttendanceGateRunsBeforeTheSlotWindowCheck() {
        // The slot window has already closed. If the gate were ordered after the
        // window check, the student would be told their window ended -- a message
        // they cannot act on, when the actual blocker is that roll call has not
        // started. Ordering is therefore asserted behaviourally here.
        LocalDateTime yesterday = AssessmentSlotTimeUtil.nowDateTime().minusDays(1);
        StudentBooking booking = bookingStartingAt(yesterday.minusHours(1), yesterday);

        when(studentBookingRepository.findActiveBooking(STUDENT_USER_ID, ASSESSMENT_ID))
                .thenReturn(List.of(booking));
        doAttendanceAbsent();

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> proctoringService.startSession(request, STUDENT_EMAIL, "127.0.0.1"));

        assertEquals(403, ex.getStatusCode().value());
        assertTrue(ex.getReason().contains("marked Present") || ex.getReason().contains("Present"),
                "an ABSENT student must be told to wait for roll call rather than that their window "
                        + "has ended, but was: " + ex.getReason());
        assertTrue(!ex.getReason().contains("window has ended"),
                "attendance must be checked before the window, but the window message won: " + ex.getReason());

        verify(assessmentAttendanceService).assertPresentForLaunch(booking);
    }

    @Test
    void theAttendanceGateRunsAfterTheBookingLookup() {
        // Mirrors the previous test from the other side: with an open window and
        // an ABSENT student, the failure must come from the attendance gate and
        // not from the booking/window machinery.
        StudentBooking booking = openWindowBooking();
        when(studentBookingRepository.findActiveBooking(STUDENT_USER_ID, ASSESSMENT_ID))
                .thenReturn(List.of(booking));
        doAttendanceAbsent();

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> proctoringService.startSession(request, STUDENT_EMAIL, "127.0.0.1"));

        assertTrue(ex.getReason().contains("Present"), ex.getReason());
        verify(studentBookingRepository).findActiveBooking(STUDENT_USER_ID, ASSESSMENT_ID);
    }

    @Test
    void anAbsentStudentCannotBypassTheGateByClaimingAnotherStudentsBooking() {
        // The gate is called with the booking resolved from the AUTHENTICATED
        // principal, never from the request body. A student who forges a
        // studentId in the body still gets their own booking checked.
        request.setStudentId(99999);

        StudentBooking ownBooking = openWindowBooking();
        when(studentBookingRepository.findActiveBooking(STUDENT_USER_ID, ASSESSMENT_ID))
                .thenReturn(List.of(ownBooking));
        doAttendanceAbsent();

        assertThrows(ResponseStatusException.class,
                () -> proctoringService.startSession(request, STUDENT_EMAIL, "127.0.0.1"));

        verify(assessmentAttendanceService).assertPresentForLaunch(ownBooking);
        verify(studentBookingRepository).findActiveBooking(STUDENT_USER_ID, ASSESSMENT_ID);
    }

    @Test
    void aPresentStudentPassesTheGateAndProceedsToSessionCreation() {
        // The positive control. Without this, every test above would also pass if
        // the gate rejected everyone -- which is exactly the kind of over-block
        // bug that silently locks out a whole cohort.
        StudentBooking booking = openWindowBooking();
        when(studentBookingRepository.findActiveBooking(STUDENT_USER_ID, ASSESSMENT_ID))
                .thenReturn(List.of(booking));

        when(sessionRepository.findByAssessment_AssessmentIdAndStudent_UserIdAndStatusInOrderByStartedAtDesc(
                anyLong(), anyInt(), any())).thenReturn(List.of());
        when(sessionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        try {
            proctoringService.startSession(request, STUDENT_EMAIL, "127.0.0.1");
        } catch (RuntimeException e) {
            throw new AssertionError("PRESENT student was blocked after the gate: " + e, e);
        }

        verify(assessmentAttendanceService).assertPresentForLaunch(booking);
        verify(sessionRepository).save(any());
    }

    /**
     * The real service raises a 403 naming the blocker. Reproduce that here so the
     * ordering assertions test the message a student would actually receive.
     */
    private void doAttendanceAbsent() {
        org.mockito.Mockito.doThrow(new ResponseStatusException(
                org.springframework.http.HttpStatus.FORBIDDEN,
                "You have not been marked Present for this session yet. Please wait for your instructor to mark attendance."))
                .when(assessmentAttendanceService).assertPresentForLaunch(any(StudentBooking.class));
    }
}