package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.repository.SystemSettingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The single source of truth for the post-slot <em>notice period</em>: how long a
 * finished booking slot keeps showing its "past slot" panel before the student's
 * Slot Booking option is re-enabled and the seat leaves the instructor's
 * Slot Booked Students roster.
 *
 * <p>The period is the Admin-configured {@code system_settings.booking_slot_cleanup_hours}
 * (the same value the retention sweep uses), measured <strong>from the slot's scheduled
 * end datetime in Asia/Kolkata</strong>. Both the student-facing level payload and the
 * instructor-facing roster therefore derive their expiry from one place and one clock,
 * so the two views can never disagree about when rebooking reopens.</p>
 *
 * <p>Nothing here writes to the database — the notice is a pure function of the stored
 * slot window and the configured hours, which is what makes it safe to compute on every
 * request and safe for the client to merely re-read.</p>
 */
@Service
@RequiredArgsConstructor
public class BookingNoticeService {

    /** Applied when the setting is unset, zero or negative. */
    static final int DEFAULT_NOTICE_HOURS = 24;

    /** The singleton {@code system_settings} row this app has always used. */
    static final Integer SETTINGS_ID = 1;
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final SystemSettingRepository systemSettingRepository;

    /**
     * The raw Admin-configured value, or {@code null} when no settings row exists.
     * Exposed separately from {@link #noticeHours()} so the retention sweep can keep its
     * documented "0 or negative disables auto-cleanup" semantics without inheriting the
     * notice fallback.
     */
    public Integer configuredNoticeHours() {
        return systemSettingRepository.findById(SETTINGS_ID)
                .map(s -> s.getBookingSlotCleanupHours())
                .orElse(null);
    }

    /**
     * The retention the sweep applies: the configured hours, or {@value #DEFAULT_NOTICE_HOURS}
     * when no settings row exists. Zero/negative are returned untouched so the sweep can keep
     * its documented "0 disables auto-cleanup" behaviour.
     */
    public Integer retentionHours() {
        Integer configured = configuredNoticeHours();
        return configured == null ? DEFAULT_NOTICE_HOURS : configured;
    }

    /**
     * The notice period actually applied to expiry: the retention when it is positive,
     * otherwise {@value #DEFAULT_NOTICE_HOURS}. A zero/negative value only ever switches the
     * destructive cleanup sweep off; it must not silently delete the student's notice window
     * from under them.
     */
    public int noticeHours() {
        Integer retention = retentionHours();
        return retention == null || retention <= 0 ? DEFAULT_NOTICE_HOURS : retention;
    }

    /** {@code slotEnd + noticeHours} in the same timezone the reference was stored in. */
    public LocalDateTime noticeEndsAt(LocalDateTime reference, int noticeHours) {
        if (reference == null) {
            return null;
        }
        return reference.plusHours(noticeHours);
    }

    /**
     * True while {@code reference + noticeHours} is still ahead of {@code istNow}.
     *
     * @param reference the slot's scheduled end datetime (IST); {@code null} ⇒ not in notice
     * @param istNow    current Asia/Kolkata wall-clock time
     */
    public boolean isWithinNotice(LocalDateTime reference, LocalDateTime istNow, int noticeHours) {
        LocalDateTime endsAt = noticeEndsAt(reference, noticeHours);
        if (endsAt == null || istNow == null || noticeHours <= 0) {
            return false;
        }
        return istNow.isBefore(endsAt);
    }

    /** Seconds left of the notice window, clamped at 0 once it has elapsed. */
    public long remainingSeconds(LocalDateTime istNow, LocalDateTime endsAt) {
        if (endsAt == null || istNow == null) {
            return 0L;
        }
        long seconds = java.time.Duration
                .between(istNow.atZone(IST).toInstant(), endsAt.atZone(IST).toInstant())
                .getSeconds();
        return Math.max(0L, seconds);
    }

    /**
     * The copy the student's past-slot panel renders. Built here — not in the browser —
     * because the notice length is configuration: the UI must not hardcode "24 hours"
     * when an Admin can change the value.
     *
     * <p>Keyed separately ({@code noticeTitle}/{@code noticeSubtitle}/{@code noticeMessage})
     * so the client keeps its legacy fallbacks when talking to an older backend.</p>
     */
    public Map<String, Object> noticeCopy(int noticeHours) {
        String label = noticeHours == 1 ? "1 hour" : noticeHours + " hours";
        String dayLabel = noticeHours == 24 ? "1 day" : label;

        Map<String, Object> copy = new LinkedHashMap<>();
        copy.put("noticePeriodHours", noticeHours);
        copy.put("noticeTitle", noticeHours == 24 ? "1-Day Notice Period"
                : noticeHours + "-Hour Notice Period");
        copy.put("noticeSubtitle", "Displayed for " + dayLabel + " after attempt");
        copy.put("noticeMessage",
                "Past slot details are shown for " + label + ". After " + dayLabel
                        + ", this panel will be cleared and the Slot Booking option will be re-enabled.");
        return copy;
    }
}
