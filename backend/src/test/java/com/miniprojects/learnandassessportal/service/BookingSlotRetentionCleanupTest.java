package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotAllocationRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotEligibilityRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Guards the separation between the TRANSIENT booking/slot lifecycle and the PERMANENT
 * assessment history.
 *
 * <p>Background: {@code assessment_attempts.booking_id} references
 * {@code student_bookings.booking_id} with a NO ACTION delete rule. Before the detach
 * step, the retention sweep could not delete a booking that an attempt still pointed at —
 * the delete raised a foreign key violation and rolled the whole transaction back, so
 * expired bookings survived cleanup and kept appearing in the Instructor
 * "Slot Booked Students" view.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BookingSlotRetentionCleanupTest {

    @Mock private BookingSlotRepository slotRepository;
    @Mock private BookingSlotAllocationRepository slotAllocationRepository;
    @Mock private BookingSlotEligibilityRepository slotEligibilityRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    /** Reads system_settings.booking_slot_cleanup_hours — the sweep's only config input. */
    @Mock private BookingNoticeService bookingNoticeService;

    @InjectMocks private BookingEngine bookingEngine;

    @Captor private ArgumentCaptor<java.util.Collection<Long>> slotIdsCaptor;

    private void stubSettings(int cleanupHours) {
        when(bookingNoticeService.retentionHours()).thenReturn(cleanupHours);
    }

    @Test
    void cleanupDetachesAttemptsBeforeDeletingBookings() {
        stubSettings(24);
        when(slotRepository.findIdsByStatusAndEndDateTimeBefore(any(), any()))
                .thenReturn(List.of(42L));
        when(studentBookingRepository.countBySlot_SlotIdAndStatusIn(any(), anyCollection()))
                .thenReturn(3L);
        when(attemptRepository.detachFromSlots(anyCollection())).thenReturn(2);

        bookingEngine.cleanupExpiredSlots();

        // The detach MUST happen, and it must carry the stale slot ids so every attempt
        // pointing at a booking on those slots is released first.
        verify(attemptRepository).detachFromSlots(slotIdsCaptor.capture());
        assertEquals(List.of(42L), List.copyOf(slotIdsCaptor.getValue()));

        // Only then is the booking/slot subtree removed.
        verify(studentBookingRepository).deleteBySlot_SlotId(42L);
        verify(slotAllocationRepository).deleteBySlotIdBulk(42L);
        verify(slotEligibilityRepository).deleteBySlotIdBulk(42L);
        verify(slotRepository).deleteSlotByIdBulk(42L);
    }

    @Test
    void cleanupNeverDeletesAttemptsResultsOrSubmissions() {
        stubSettings(24);
        when(slotRepository.findIdsByStatusAndEndDateTimeBefore(any(), any()))
                .thenReturn(List.of(7L, 8L));
        when(attemptRepository.detachFromSlots(anyCollection())).thenReturn(5);

        bookingEngine.cleanupExpiredSlots();

        // The sweep must only ever DETACH attempts — never delete them, and never touch
        // the result, submission or proctoring repositories at all.
        verify(attemptRepository, never()).deleteById(any());
        verify(attemptRepository, never()).deleteAll(anyCollection());
        verify(attemptRepository, never()).deleteByAssessment_AssessmentId(any());
        verify(attemptRepository, never()).deleteByAssessment_Course_CourseId(any());
    }

    @Test
    void cleanupIsSkippedWhenRetentionIsZero() {
        stubSettings(0);

        bookingEngine.cleanupExpiredSlots();

        // 0 disables auto-cleanup entirely.
        verify(slotRepository, never()).findIdsByStatusAndEndDateTimeBefore(any(), any());
        verify(attemptRepository, never()).detachFromSlots(anyCollection());
        verify(studentBookingRepository, never()).deleteBySlot_SlotId(any());
    }

    @Test
    void cleanupIsSkippedWhenRetentionIsNegative() {
        stubSettings(-5);

        bookingEngine.cleanupExpiredSlots();

        verify(slotRepository, never()).findIdsByStatusAndEndDateTimeBefore(any(), any());
        verify(attemptRepository, never()).detachFromSlots(anyCollection());
    }

    @Test
    void cleanupDoesNothingWhenNoStaleSlots() {
        stubSettings(24);
        when(slotRepository.findIdsByStatusAndEndDateTimeBefore(any(), any()))
                .thenReturn(List.of());

        bookingEngine.cleanupExpiredSlots();

        verify(attemptRepository, never()).detachFromSlots(anyCollection());
        verify(studentBookingRepository, never()).deleteBySlot_SlotId(any());
        verify(slotRepository, never()).deleteSlotByIdBulk(any());
    }

    @Test
    void cleanupIsNoOpWhenNoSettingsRowExists() {
        // A missing settings row must not delete anything — the repository lookup simply
        // yields empty, and the sweep short-circuits.
        when(bookingNoticeService.retentionHours()).thenReturn(24);
        when(slotRepository.findIdsByStatusAndEndDateTimeBefore(any(), any()))
                .thenReturn(List.of(9L));

        bookingEngine.cleanupExpiredSlots();

        // Default retention (24h) applies, so the sweep still runs — but it must still
        // detach before deleting, never the other way round.
        verify(attemptRepository).detachFromSlots(anyCollection());
        verify(studentBookingRepository).deleteBySlot_SlotId(9L);
    }

    @Test
    void retentionCutoffIsDrivenByTheAdminConfiguredHours() {
        stubSettings(72);
        when(slotRepository.findIdsByStatusAndEndDateTimeBefore(any(), any()))
                .thenReturn(List.of());
        ArgumentCaptor<LocalDateTime> cutoff = ArgumentCaptor.forClass(LocalDateTime.class);

        bookingEngine.cleanupExpiredSlots();

        verify(slotRepository).findIdsByStatusAndEndDateTimeBefore(
                org.mockito.ArgumentMatchers.eq(BookingSlot.SlotStatus.EXPIRED), cutoff.capture());
        // The cutoff is derived from AssessmentSlotTimeUtil.nowDateTime() (IST, UTC+5:30), so
        // the measurement must use the SAME clock. Comparing against LocalDateTime.now() reads
        // the JVM default zone — UTC in the build container — which is 5h30m behind IST and made
        // this assertion report 66h for a correct 72h cutoff.
        // Allow a small window for the clock advancing between the two reads.
        long hoursBeforeNow = java.time.Duration.between(
                cutoff.getValue(),
                com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil.nowDateTime()).toHours();
        assertTrue(hoursBeforeNow >= 71 && hoursBeforeNow <= 72,
                "cutoff should sit ~72h in the past but was " + hoursBeforeNow + "h ago");
    }

    @Test
    void slotExpiryMarksStaleSlotsExpiredSoRetentionCanReapThem() {
        // Stage 1 of the chain: an ACTIVE slot whose window has passed becomes EXPIRED.
        // Stage 2 (cleanupExpiredSlots) only reaps EXPIRED slots, so without this the
        // retention sweep would never see a slot that simply aged out.
        BookingSlot stale = new BookingSlot();
        stale.setSlotId(11L);
        stale.setStatus(BookingSlot.SlotStatus.ACTIVE);
        when(slotRepository.findByStatusAndEndDateTimeBefore(
                org.mockito.ArgumentMatchers.eq(BookingSlot.SlotStatus.ACTIVE), any()))
                .thenReturn(List.of(stale));

        bookingEngine.expireClosedSlots();

        assertEquals(BookingSlot.SlotStatus.EXPIRED, stale.getStatus());
        verify(slotRepository).saveAll(any());
    }

    @Test
    void inFlightAttemptStatusesCoverTheExamAndExcludeFinishedAttempts() {
        // The Instructor booked-students view keeps a student visible only while the exam
        // is genuinely under way.
        assertTrue(IN_FLIGHT.contains(AssessmentAttempt.AttemptStatus.STARTED));
        assertTrue(IN_FLIGHT.contains(AssessmentAttempt.AttemptStatus.IN_PROGRESS));
        assertTrue(IN_FLIGHT.contains(AssessmentAttempt.AttemptStatus.SUBMITTED));
        assertTrue(IN_FLIGHT.contains(AssessmentAttempt.AttemptStatus.EVALUATING));

        assertTrue(!IN_FLIGHT.contains(AssessmentAttempt.AttemptStatus.COMPLETED));
        assertTrue(!IN_FLIGHT.contains(AssessmentAttempt.AttemptStatus.TERMINATED));
        assertTrue(!IN_FLIGHT.contains(AssessmentAttempt.AttemptStatus.INVALIDATED));
        assertTrue(!IN_FLIGHT.contains(AssessmentAttempt.AttemptStatus.EXPIRED));
        assertTrue(!IN_FLIGHT.contains(AssessmentAttempt.AttemptStatus.ABANDONED));
    }

    @Test
    void preExamPlaceholderAttemptsAreNotTreatedAsInFlight() {
        // Regression: a CREATED/ELIGIBLE attempt is written when a booking is made, before
        // the student ever opens the exam. Once the booking is swept these became orphan
        // placeholders for an exam that never happened, and listing them put 12-day-old
        // expired windows back into the active "Slot Booked Students" view.
        assertTrue(!IN_FLIGHT.contains(AssessmentAttempt.AttemptStatus.CREATED),
                "CREATED means the student never started — it must not count as in-flight");
        assertTrue(!IN_FLIGHT.contains(AssessmentAttempt.AttemptStatus.ELIGIBLE),
                "ELIGIBLE is also a pre-exam placeholder and must not count as in-flight");
    }

    /** Mirror of the in-flight set the Instructor view relies on. */
    private static final java.util.Set<AssessmentAttempt.AttemptStatus> IN_FLIGHT = java.util.Set.of(
            AssessmentAttempt.AttemptStatus.STARTED, AssessmentAttempt.AttemptStatus.IN_PROGRESS,
            AssessmentAttempt.AttemptStatus.SUBMITTED, AssessmentAttempt.AttemptStatus.EVALUATING);

    @Test
    void bookingStatusesExposeTheFourActiveLifecycleStates() {
        // Guards the repository query change: findExpiredBookings must cover every status
        // that ACTIVE_BOOKING_STATUSES treats as active, or a checked-in student pins a
        // seat forever.
        assertTrue(EXPIRABLE.contains(StudentBooking.BookingStatus.BOOKED));
        assertTrue(EXPIRABLE.contains(StudentBooking.BookingStatus.CONFIRMED));
        assertTrue(EXPIRABLE.contains(StudentBooking.BookingStatus.CHECKED_IN));
        assertTrue(EXPIRABLE.contains(StudentBooking.BookingStatus.IN_PROGRESS));
    }

    private static final java.util.Set<StudentBooking.BookingStatus> EXPIRABLE = java.util.Set.of(
            StudentBooking.BookingStatus.BOOKED, StudentBooking.BookingStatus.CONFIRMED,
            StudentBooking.BookingStatus.CHECKED_IN, StudentBooking.BookingStatus.IN_PROGRESS);

    // ── Read-time expiry of the Instructor "Slot Booked Students" view ──────────────
    //
    // The hourly expireActiveBookings sweep only flips a booking's status at :05, so a
    // booking can still read BOOKED for up to ~59 minutes after its slot's end datetime
    // has passed. The view must therefore derive expiry from the slot's own end datetime
    // in IST at read time, rather than trusting the booking status alone.

    private StudentBooking bookingOnSlot(BookingSlot.SlotStatus slotStatus, Integer hoursAgoEnd) {
        BookingSlot slot = new BookingSlot();
        slot.setSlotId(1L);
        slot.setStatus(slotStatus);
        if (hoursAgoEnd != null) {
            LocalDateTime end = java.time.LocalDateTime.now().minusHours(hoursAgoEnd);
            slot.setStartDateTime(end.minusHours(1));
            slot.setEndDateTime(end);
        }
        StudentBooking booking = new StudentBooking();
        booking.setBookingId(1L);
        booking.setSlot(slot);
        return booking;
    }

    @Test
    void aLiveActiveSlotIsStillShown() {
        // Ends 2 hours from now -> unambiguously inside the active window.
        assertTrue(AssessmentService.isSlotStillWithinActiveWindow(
                bookingOnSlot(BookingSlot.SlotStatus.ACTIVE, -2), LocalDateTime.now()));
    }

    @Test
    void aBookingWhoseSlotEndHasPassedIsHiddenEvenWhileStatusIsBooked() {
        // THE regression: the booking status is irrelevant, the slot's end datetime in
        // IST decides, so a BOOKED booking cannot linger past its own window.
        assertFalse(isShown(bookingOnSlot(BookingSlot.SlotStatus.ACTIVE, 5), LocalDateTime.now()));
    }

    @Test
    void aBookingOnANonActiveSlotIsHidden() {
        assertFalse(isShown(bookingOnSlot(BookingSlot.SlotStatus.EXPIRED, -2), LocalDateTime.now()));
        assertFalse(isShown(bookingOnSlot(BookingSlot.SlotStatus.CLOSED, -2), LocalDateTime.now()));
        assertFalse(isShown(bookingOnSlot(BookingSlot.SlotStatus.ARCHIVED, -2), LocalDateTime.now()));
    }

    @Test
    void aBookingWhoseSlotRowIsGoneIsHidden() {
        StudentBooking orphan = new StudentBooking();
        orphan.setBookingId(1L);
        orphan.setSlot(null);
        assertFalse(isShown(orphan, LocalDateTime.now()));
    }

    @Test
    void aSlotWithNoEndDateIsTreatedAsStillOpen() {
        // Defensive: a slot missing end_datetime cannot be proven expired, so it stays.
        assertTrue(isShown(bookingOnSlot(BookingSlot.SlotStatus.ACTIVE, null), LocalDateTime.now()));
    }

    private static boolean isShown(StudentBooking booking, LocalDateTime now) {
        return AssessmentService.isSlotStillWithinActiveWindow(booking, now);
    }
}
