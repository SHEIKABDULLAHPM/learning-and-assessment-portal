package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.ObjectProvider;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pins that BOTH attempt writers record the booking that produced the attempt.
 *
 * <p>Background: V045 added {@code assessment_attempts.booking_id} to record exactly this
 * provenance, and V047 dropped the legacy {@code slot_id} that used to carry it. But
 * neither writer ever set the field — {@code BookingEngine.createAttemptForBooking} and
 * {@code AssessmentService.createAttemptFromBooking} both had the booking in scope and
 * omitted it — so the column stayed NULL for every row ever created. Three consequences,
 * all silent:
 *
 * <ul>
 *   <li>{@code AssessmentAttemptRepository.detachFromSlots} was a guaranteed no-op, even
 *       though the retention sweep depends on it before deleting bookings.</li>
 *   <li>Any booking-scoped lookup had nothing to join on and fell back to
 *       {@code AssessmentService.findBookingForAttempt}'s booked_at-proximity guess.</li>
 *   <li>The FK's intended {@code ON DELETE SET NULL} rule (V081) had nothing to act on.</li>
 * </ul>
 *
 * <p>These tests assert the link is written, because "the column exists and is nullable"
 * is exactly what let the omission pass unnoticed.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Attempt writers record their booking (assessment_attempts.booking_id)")
class AttemptBookingLinkTest {

    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private UserRepository userRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private ObjectProvider<LevelProgressionService> levelProgressionServiceProvider;
    @Mock private LevelProgressionService levelProgressionService;

    @InjectMocks private AssessmentService assessmentService;

    private static final Long ASSESSMENT_ID = 6098L;
    private static final Integer STUDENT_ID = 5210;
    private static final Long BOOKING_ID = 99999L;

    private StudentBooking booking() {
        User student = User.builder().userId(STUDENT_ID)
                .email("student0001@test.com").role(User.Role.STUDENT).build();
        Course course = new Course();
        course.setCourseId(1);
        Assessment assessment = Assessment.builder().assessmentId(ASSESSMENT_ID)
                .course(course).durationMinutes(60).build();
        BookingSlot slot = BookingSlot.builder()
                .startDateTime(LocalDateTime.of(2026, 10, 4, 20, 45))
                .endDateTime(LocalDateTime.of(2026, 10, 4, 21, 45))
                .build();
        return StudentBooking.builder()
                .bookingId(BOOKING_ID)
                .assessment(assessment)
                .student(student)
                .slot(slot)
                .status(StudentBooking.BookingStatus.BOOKED)
                .build();
    }

    /**
     * The lazy "no attempt yet" path in {@code AssessmentService.bindAttemptAtStart}.
     * With no resolvable existing attempt it builds one from the active booking, and that
     * newly built attempt must carry the booking.
     */
    @Test
    @DisplayName("AssessmentService.bindAttemptAtStart links the attempt it creates to its booking")
    void bindAttemptAtStartLinksTheBookingOntoTheNewAttempt() {
        StudentBooking booking = booking();
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(booking.getAssessment()));
        when(userRepository.findById(STUDENT_ID)).thenReturn(Optional.of(booking.getStudent()));
        when(studentBookingRepository.findActiveBooking(STUDENT_ID, ASSESSMENT_ID))
                .thenReturn(List.of(booking));
        when(levelProgressionServiceProvider.getObject()).thenReturn(levelProgressionService);
        when(levelProgressionService.registerAssessmentAttempt(anyInt(), any())).thenReturn(1);
        when(attemptRepository.countByAssessment_AssessmentIdAndStudent_UserId(anyLong(), anyInt()))
                .thenReturn(0L);
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                anyLong(), anyInt())).thenReturn(Optional.empty());
        // Persist returns the argument so the captured instance is the one the caller got.
        when(attemptRepository.save(any(AssessmentAttempt.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        AssessmentAttempt attempt = assessmentService.bindAttemptAtStart(ASSESSMENT_ID, STUDENT_ID, null, "dev");

        assertNotNull(attempt, "an attempt should have been created from the active booking");

        // The object handed back to the caller must already carry the booking...
        assertNotNull(attempt.getBooking(),
                "attempt.booking must be set — otherwise booking_id stays NULL forever");
        assertSame(booking, attempt.getBooking());
        assertEquals(BOOKING_ID, attempt.getBooking().getBookingId());

        // ...and so must every instance handed to the repository. bindAttemptAtStart saves
        // twice (create, then promote to ELIGIBLE), so assert on all of them rather than
        // pinning an exact call count that is incidental to this behaviour.
        ArgumentCaptor<AssessmentAttempt> saved = ArgumentCaptor.forClass(AssessmentAttempt.class);
        verify(attemptRepository, atLeastOnce()).save(saved.capture());
        assertTrue(saved.getAllValues().stream()
                        .allMatch(a -> a.getBooking() != null
                                && BOOKING_ID.equals(a.getBooking().getBookingId())),
                "every persisted attempt must reference its booking, saw: "
                        + saved.getAllValues().stream().map(a -> String.valueOf(a.getBooking())).toList());
    }

    /**
     * The entity must actually map the column. Without the {@code booking} field the two
     * writer fixes above could not compile, and with a wrong {@code JoinColumn} the value
     * would be written to the wrong column while still looking correct in a unit test.
     */
    @Test
    @DisplayName("AssessmentAttempt maps booking to the booking_id column")
    void entityMapsBookingToBookingIdColumn() throws Exception {
        jakarta.persistence.JoinColumn join =
                AssessmentAttempt.class.getDeclaredField("booking")
                        .getAnnotation(jakarta.persistence.JoinColumn.class);

        assertNotNull(join, "AssessmentAttempt.booking must declare @JoinColumn");
        assertEquals("booking_id", join.name());
        assertEquals(jakarta.persistence.FetchType.LAZY,
                AssessmentAttempt.class.getDeclaredField("booking")
                        .getAnnotation(jakarta.persistence.ManyToOne.class).fetch());
    }

    /**
     * G11 — the lazy claim must NOT spend a second per-cycle seat.
     *
     * <p>When an instructor CONTINUEs a terminated attempt, the student resumes the SAME
     * booking. {@code createAttemptFromBooking} then runs as a lazy claim, but the seat was
     * already counted against the student's per-cycle budget when the booking was made.
     * Registering again would spend a second attempt on one seat, so repeated
     * terminate → continue cycles silently consumed the student's whole attempt budget
     * while the UI kept showing one seat.
     *
     * <p>The fix: a booking that already owns an attempt inherits that attempt's cycle and
     * skips the registration entirely; only a booking with no linked attempt row (legacy
     * pre-V035 bookings) registers.
     */
    @Test
    @DisplayName("Lazy claim inherits the booking seat's cycle and never registers a second seat")
    void lazyClaimInheritsTheCycleOfTheBookingSeatAndNeverRegistersTwice() {
        StudentBooking booking = booking();
        // The seat's attempt: booked at book time, later terminated by the instructor.
        AssessmentAttempt seatAttempt = AssessmentAttempt.builder()
                .attemptId(70001L)
                .assessment(booking.getAssessment())
                .student(booking.getStudent())
                .booking(booking)
                .attemptNumber(1)
                .attemptCycle(3)
                .status(AssessmentAttempt.AttemptStatus.TERMINATED)
                .build();

        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(booking.getAssessment()));
        when(userRepository.findById(STUDENT_ID)).thenReturn(Optional.of(booking.getStudent()));
        when(studentBookingRepository.findActiveBooking(STUDENT_ID, ASSESSMENT_ID))
                .thenReturn(List.of(booking));
        when(levelProgressionServiceProvider.getObject()).thenReturn(levelProgressionService);
        when(levelProgressionService.registerAssessmentAttempt(anyInt(), any())).thenReturn(1);
        when(attemptRepository.countByAssessment_AssessmentIdAndStudent_UserId(anyLong(), anyInt()))
                .thenReturn(1L);
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                anyLong(), anyInt())).thenReturn(Optional.of(seatAttempt));
        // The booking already owns an attempt → the seat was counted at book time.
        when(attemptRepository.findByBooking_BookingId(BOOKING_ID)).thenReturn(List.of(seatAttempt));
        when(attemptRepository.save(any(AssessmentAttempt.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        AssessmentAttempt attempt = assessmentService.bindAttemptAtStart(ASSESSMENT_ID, STUDENT_ID, null, "dev");

        assertNotNull(attempt, "the lazy claim should have created the continuation attempt");
        assertEquals(3, attempt.getAttemptCycle(),
                "the continuation must stay in the cycle the booking seat was counted in");
        assertSame(seatAttempt, attempt.getParentAttempt(),
                "the continuation must link back to the attempt it supersedes");
        assertEquals(BOOKING_ID, attempt.getBooking().getBookingId(),
                "the continuation must stay bound to the same booking");
        assertEquals(2, attempt.getAttemptNumber(),
                "the continuation gets the next attempt number, not a repeated one");
        verify(levelProgressionService, never()).registerAssessmentAttempt(anyInt(), any());
    }
}
}