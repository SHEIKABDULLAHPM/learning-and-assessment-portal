package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the second half of the Instructor "Slot Booked Students" visibility rule: a booking
 * whose slot has ended stays listed for exactly the configured notice window.
 *
 * <p>The regression this guards: an unattended seat's booking is flipped to EXPIRED by the
 * retention sweep and its slot to EXPIRED too, so it fell out of both the active-status
 * query and {@link AssessmentService#isSlotStillWithinActiveWindow} — the roster showed
 * "no bookings" for a student the Learn page was still showing a past-slot panel for.</p>
 */
class BookingNoticeWindowTest {

    private static final int NOTICE_24H = 24;

    private static StudentBooking bookingEnding(int hoursFromNow, BookingSlot.SlotStatus status) {
        BookingSlot slot = new BookingSlot();
        slot.setSlotId(9117L);
        slot.setStatus(status);
        slot.setStartDateTime(LocalDateTime.now().plusHours(hoursFromNow - 1));
        slot.setEndDateTime(LocalDateTime.now().plusHours(hoursFromNow));
        StudentBooking booking = new StudentBooking();
        booking.setBookingId(99907L);
        booking.setSlot(slot);
        return booking;
    }

    @Test
    void anUnattendedSeatStaysListedForTheWholeNoticeWindow() {
        // THE case in production: slot already over, slot row EXPIRED, booking EXPIRED.
        StudentBooking unattended = bookingEnding(-1, BookingSlot.SlotStatus.EXPIRED);
        LocalDateTime now = LocalDateTime.now();

        assertFalse(AssessmentService.isSlotStillWithinActiveWindow(unattended, now),
                "the active window must already be closed");
        assertTrue(AssessmentService.isBookingWithinNoticeWindow(unattended, now, NOTICE_24H),
                "but the notice window keeps the seat on the roster");
    }

    @Test
    void theSeatLeavesTheRosterTheMomentTheNoticeElapses() {
        LocalDateTime now = LocalDateTime.now();
        assertFalse(AssessmentService.isBookingWithinNoticeWindow(
                bookingEnding(-25, BookingSlot.SlotStatus.EXPIRED), now, NOTICE_24H));
        assertFalse(AssessmentService.isBookingWithinNoticeWindow(
                bookingEnding(-23, BookingSlot.SlotStatus.EXPIRED), now, 12),
                "a shorter configured period closes sooner");
    }

    @Test
    void aCompletedSeatInsideItsWindowIsListedToo() {
        // A student who DID attend finishes with status COMPLETED — also not active, also
        // needed on the roster while their panel is still up.
        assertTrue(AssessmentService.isBookingWithinNoticeWindow(
                bookingEnding(-2, BookingSlot.SlotStatus.EXPIRED), LocalDateTime.now(), NOTICE_24H));
    }

    @Test
    void aStillLiveSlotSatisfiesBothGates() {
        LocalDateTime now = LocalDateTime.now();
        StudentBooking live = bookingEnding(2, BookingSlot.SlotStatus.ACTIVE);
        assertTrue(AssessmentService.isSlotStillWithinActiveWindow(live, now));
        assertTrue(AssessmentService.isBookingWithinNoticeWindow(live, now, NOTICE_24H));
    }

    @Test
    void aBookingWithoutASlotOrWindowEndIsNeverInsideNotice() {
        LocalDateTime now = LocalDateTime.now();
        StudentBooking noSlot = new StudentBooking();
        noSlot.setBookingId(1L);
        assertFalse(AssessmentService.isBookingWithinNoticeWindow(noSlot, now, NOTICE_24H));

        BookingSlot noEnd = new BookingSlot();
        noEnd.setStatus(BookingSlot.SlotStatus.EXPIRED);
        noSlot.setSlot(noEnd);
        assertFalse(AssessmentService.isBookingWithinNoticeWindow(noSlot, now, NOTICE_24H));
    }

    @Test
    void aNonPositiveNoticePeriodDisablesTheNoticeGate() {
        LocalDateTime now = LocalDateTime.now();
        StudentBooking justEnded = bookingEnding(-1, BookingSlot.SlotStatus.EXPIRED);
        assertFalse(AssessmentService.isBookingWithinNoticeWindow(justEnded, now, 0));
        assertFalse(AssessmentService.isBookingWithinNoticeWindow(justEnded, now, -24));
    }
}
