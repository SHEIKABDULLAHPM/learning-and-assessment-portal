package com.miniprojects.learnandassessportal.util;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

/**
 * Single source of truth for the timezone used by assessment slot windows.
 *
 * Slot hours are entered and displayed in Indian Standard Time (IST,
 * Asia/Kolkata). Every "now" / "today" comparison against slot windows must
 * therefore also run in IST — otherwise a UTC JVM (the Docker default) compares
 * UTC wall-clock time against IST slot hours and the slot gate never lines up
 * (e.g. a 15:00–16:00 IST slot can never be entered from a UTC clock).
 */
public final class AssessmentSlotTimeUtil {

    /**
     * Authoritative business timezone for assessment slot windows. Defaults to IST.
     * Overridable at startup via {@code app.assessment.timezone} (e.g. through the
     * container TZ env). Every "now"/"today" comparison must run through this util so
     * the configured business timezone is explicitly respected, not the JVM default.
     */
    private static volatile ZoneId slotZone = ZoneId.of("Asia/Kolkata");

    public static ZoneId slotZone() {
        return slotZone;
    }

    /** Called once at Spring startup from the configured {@code app.assessment.timezone}. */
    public static void configure(ZoneId zone) {
        if (zone != null) {
            slotZone = zone;
        }
    }

    private AssessmentSlotTimeUtil() {
    }

    public static LocalTime now() {
        return LocalTime.now(slotZone);
    }

    public static LocalDate today() {
        return LocalDate.now(slotZone);
    }

    public static LocalDateTime nowDateTime() {
        return LocalDateTime.now(slotZone);
    }

    /**
     * Convert an IST wall-clock instant to epoch milliseconds (UTC). Used to hand
     * an absolute deadline to the browser so its countdown ticks from a stable
     * anchor instead of re-deriving minutes from every server update.
     *
     * @return the epoch millis, or {@code 0} when {@code dateTime} is null
     */
    public static long toEpochMillis(LocalDateTime dateTime) {
        return dateTime == null ? 0L : dateTime.atZone(slotZone).toInstant().toEpochMilli();
    }

    /**
     * Whole seconds remaining until {@code deadline} on the business clock.
     * Never negative: an elapsed deadline reads as {@code 0}.
     */
    public static long secondsUntil(LocalDateTime deadline) {
        if (deadline == null) {
            return 0L;
        }
        return Math.max(0L, Duration.between(nowDateTime(), deadline).getSeconds());
    }
}
