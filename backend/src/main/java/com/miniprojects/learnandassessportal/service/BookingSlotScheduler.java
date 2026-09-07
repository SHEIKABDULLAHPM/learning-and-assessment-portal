package com.miniprojects.learnandassessportal.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Automatically generates booking slots on a daily schedule.
 *
 * Runs at 00:05 every day (cron: "5 0 * * * *") so that slots for the
 * upcoming days are always available for students to book.  The 5-minute
 * offset avoids clashing with midnight batch jobs.
 *
 * Also runs once at application startup (fixedDelay = 0) so slots are
 * immediately available after a deploy or restart without waiting for
 * midnight.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BookingSlotScheduler {

    private final BookingSlotGenerator slotGenerator;

    /**
     * Daily generation — runs at 00:05 every day.
     * Covers today through the latest end-date across all active schedules.
     */
    @Scheduled(cron = "5 0 * * * *")
    public void dailySlotGeneration() {
        log.info("Running daily booking slot generation...");
        try {
            int generated = slotGenerator.generateAllSlots();
            log.info("Daily slot generation complete — {} slots generated", generated);
        } catch (Exception ex) {
            log.error("Daily slot generation failed: {}", ex.getMessage(), ex);
        }
    }

    /**
     * Startup generation — runs once after the application context is ready.
     * Ensures slots are available immediately after deploy without waiting
     * for the next midnight run.
     */
    @Scheduled(initialDelay = 5000, fixedDelay = Long.MAX_VALUE)
    public void startupSlotGeneration() {
        log.info("Running startup booking slot generation...");
        try {
            int generated = slotGenerator.generateAllSlots();
            log.info("Startup slot generation complete — {} slots generated", generated);
        } catch (Exception ex) {
            log.error("Startup slot generation failed: {}", ex.getMessage(), ex);
        }
    }
}
