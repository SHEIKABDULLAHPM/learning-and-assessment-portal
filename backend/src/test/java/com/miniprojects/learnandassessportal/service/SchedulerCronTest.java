package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.LearnandassessportalApplication;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;

import java.lang.reflect.Method;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the production schedules to Asia/Kolkata wall-clock time.
 *
 * <p>The retention sweep must run once a day at 03:00 IST and the booking-slot
 * sweep at minute 10 of every hour. The cron strings are read from the live
 * {@code @Scheduled} annotations (not copied), so a changed schedule fails
 * here instead of silently drifting. {@code CronExpression} evaluates in the
 * supplied zone, mirroring the container TZ (Asia/Kolkata, verified live).
 */
class SchedulerCronTest {

    private static String cronOf(Class<?> bean, String method) throws Exception {
        Method m = bean.getDeclaredMethod(method);
        Scheduled scheduled = m.getAnnotation(Scheduled.class);
        assertNotNull(scheduled, method + " must stay @Scheduled");
        return scheduled.cron();
    }

    @Test
    void schedulingIsEnabled() {
        assertTrue(LearnandassessportalApplication.class
                .isAnnotationPresent(EnableScheduling.class),
                "Without @EnableScheduling no @Scheduled cron ever fires");
    }

    @Test
    void evidenceCleanupRunsDailyAt0300IST() throws Exception {
        String cron = cronOf(EvidenceRetentionService.class, "runScheduled");
        CronExpression expression = CronExpression.parse(cron);

        // Mid-morning Tuesday -> next run is Wednesday 03:00, not any earlier.
        assertEquals(LocalDateTime.of(2026, 10, 21, 3, 0),
                expression.next(LocalDateTime.of(2026, 10, 20, 10, 0)));
        // Just after 03:00 -> next run is the following day (exactly once daily).
        assertEquals(LocalDateTime.of(2026, 10, 21, 3, 0),
                expression.next(LocalDateTime.of(2026, 10, 20, 3, 0, 1)));
        // Just before 03:00 -> today 03:00.
        assertEquals(LocalDateTime.of(2026, 10, 20, 3, 0),
                expression.next(LocalDateTime.of(2026, 10, 20, 2, 59, 59)));
    }

    @Test
    void bookingCleanupRunsAtMinute10Hourly() throws Exception {
        String cron = cronOf(BookingEngine.class, "cleanupExpiredSlots");
        CronExpression expression = CronExpression.parse(cron);

        assertEquals(LocalDateTime.of(2026, 10, 20, 10, 10),
                expression.next(LocalDateTime.of(2026, 10, 20, 9, 58)));
        // Just after a tick -> the next hour, never twice in one hour.
        assertEquals(LocalDateTime.of(2026, 10, 20, 11, 10),
                expression.next(LocalDateTime.of(2026, 10, 20, 10, 10, 1)));
    }

    @Test
    void evidenceCleanupRunsIndependentlyOfOtherSweeps() throws Exception {
        // Guard against a future "consolidation" that merges the sweeps: the two
        // crons must stay different schedules on different methods.
        String evidence = cronOf(EvidenceRetentionService.class, "runScheduled");
        String booking = cronOf(BookingEngine.class, "cleanupExpiredSlots");
        assertTrue(!evidence.equals(booking), "sweeps must keep their own schedules");
        assertEquals("0 0 3 * * *", evidence);
        assertEquals("0 10 * * * *", booking);
    }
}
