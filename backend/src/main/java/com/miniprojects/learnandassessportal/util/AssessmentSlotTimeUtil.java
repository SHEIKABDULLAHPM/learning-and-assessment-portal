package com.miniprojects.learnandassessportal.util;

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

    public static final ZoneId SLOT_ZONE = ZoneId.of("Asia/Kolkata");

    private AssessmentSlotTimeUtil() {
    }

    public static LocalTime now() {
        return LocalTime.now(SLOT_ZONE);
    }

    public static LocalDate today() {
        return LocalDate.now(SLOT_ZONE);
    }

    public static LocalDateTime nowDateTime() {
        return LocalDateTime.now(SLOT_ZONE);
    }
}
