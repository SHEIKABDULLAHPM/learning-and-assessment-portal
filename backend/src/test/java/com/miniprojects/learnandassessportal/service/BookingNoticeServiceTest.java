package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.SystemSetting;
import com.miniprojects.learnandassessportal.repository.SystemSettingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * Pins the configured post-slot notice period: length comes from
 * {@code system_settings.booking_slot_cleanup_hours}, expiry is that length measured from
 * the slot's scheduled end, and the copy the student's panel renders is generated from the
 * same number instead of being hardcoded in the browser.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BookingNoticeServiceTest {

    @Mock private SystemSettingRepository systemSettingRepository;

    @InjectMocks private BookingNoticeService bookingNoticeService;

    private void givenSettings(Integer cleanupHours) {
        SystemSetting setting = new SystemSetting();
        setting.setBookingSlotCleanupHours(cleanupHours);
        when(systemSettingRepository.findById(1)).thenReturn(Optional.of(setting));
    }

    private void givenNoSettingsRow() {
        when(systemSettingRepository.findById(1)).thenReturn(Optional.empty());
    }

    @Test
    void noticeHoursUsesTheAdminConfiguredValue() {
        givenSettings(48);
        assertEquals(48, bookingNoticeService.noticeHours());
        assertEquals(48, bookingNoticeService.retentionHours());
    }

    @Test
    void aMissingSettingsRowFallsBackToTheDocumentedDefault() {
        givenNoSettingsRow();
        assertEquals(24, bookingNoticeService.noticeHours());
        assertEquals(24, bookingNoticeService.retentionHours());
    }

    @Test
    void zeroAndNegativeRetentionStillProduceANoticeWindow() {
        // 0/negative only switch the destructive cleanup sweep off. They must not take the
        // student's notice panel away with them.
        givenSettings(0);
        assertEquals(0, bookingNoticeService.retentionHours());
        assertEquals(24, bookingNoticeService.noticeHours());

        givenSettings(-5);
        assertEquals(-5, bookingNoticeService.retentionHours());
        assertEquals(24, bookingNoticeService.noticeHours());
    }

    @Test
    void theNoticeEndsExactlyNoticeHoursAfterTheSlotEnd() {
        givenSettings(24);
        LocalDateTime slotEnd = LocalDateTime.of(2026, 10, 5, 12, 30);
        assertEquals(slotEnd.plusHours(24), bookingNoticeService.noticeEndsAt(slotEnd, 24));

        assertEquals(slotEnd.plusHours(6), bookingNoticeService.noticeEndsAt(slotEnd, 6));
        assertNull(bookingNoticeService.noticeEndsAt(null, 24));
    }

    @Test
    void theWindowIsOpenForTheWholePeriodAndClosesTheInstantItElapses() {
        givenSettings(24);
        LocalDateTime slotEnd = LocalDateTime.of(2026, 10, 5, 12, 30);
        LocalDateTime endsAt = slotEnd.plusHours(24); // 2026-10-06 12:30

        assertTrue(bookingNoticeService.isWithinNotice(slotEnd, slotEnd.plusMinutes(1), 24));
        assertTrue(bookingNoticeService.isWithinNotice(slotEnd, endsAt.minusSeconds(1), 24));
        assertFalse(bookingNoticeService.isWithinNotice(slotEnd, endsAt, 24));
        assertFalse(bookingNoticeService.isWithinNotice(slotEnd, endsAt.plusSeconds(1), 24));
    }

    @Test
    void aMissingReferenceOrANonPositiveWindowIsNeverInNotice() {
        givenSettings(24);
        LocalDateTime now = LocalDateTime.of(2026, 10, 5, 14, 0);
        assertFalse(bookingNoticeService.isWithinNotice(null, now, 24));
        assertFalse(bookingNoticeService.isWithinNotice(now.minusHours(1), null, 24));
        assertFalse(bookingNoticeService.isWithinNotice(now.minusHours(1), now, 0));
    }

    @Test
    void remainingSecondsCountsDownToZeroAndNeverGoesNegative() {
        LocalDateTime now = LocalDateTime.of(2026, 10, 5, 14, 0);
        assertEquals(3600L, bookingNoticeService.remainingSeconds(now, now.plusHours(1)));
        assertEquals(0L, bookingNoticeService.remainingSeconds(now, now.minusHours(1)));
        assertEquals(0L, bookingNoticeService.remainingSeconds(now, null));
        assertEquals(0L, bookingNoticeService.remainingSeconds(null, now));
    }

    @Test
    void theDefaultNoticeCopyKeepsTheWordingThePanelAlreadyShips() {
        Map<String, Object> copy = bookingNoticeService.noticeCopy(24);
        assertEquals(24, copy.get("noticePeriodHours"));
        assertEquals("1-Day Notice Period", copy.get("noticeTitle"));
        assertEquals("Displayed for 1 day after attempt", copy.get("noticeSubtitle"));
        assertEquals("Past slot details are shown for 24 hours. After 1 day, this panel "
                + "will be cleared and the Slot Booking option will be re-enabled.",
                copy.get("noticeMessage"));
    }

    @Test
    void aNonDefaultNoticePeriodIsWhatThePanelIsTold() {
        Map<String, Object> copy = bookingNoticeService.noticeCopy(6);
        assertEquals(6, copy.get("noticePeriodHours"));
        assertEquals("6-Hour Notice Period", copy.get("noticeTitle"));
        assertEquals("Displayed for 6 hours after attempt", copy.get("noticeSubtitle"));
        assertTrue(String.valueOf(copy.get("noticeMessage")).contains("6 hours"));
        assertFalse(String.valueOf(copy.get("noticeMessage")).contains("24 hours"));
    }
}
