-- =============================================================================
-- sample_venues_booking.sql
-- Sample data for the Venue + Booking systems (venues → venue_allocations →
-- allocation_schedules → allocation_eligibilities), designed to be exercised
-- through Bulk Slot Generation:
--
--   * ALL allocation_schedules are DATE-LESS "template" schedules, so seeding
--     produces ZERO booking slots. Slots are materialized only when the admin
--     runs "Bulk Generate" with explicit Slot Dates (or the per-schedule
--     regenerate action). This isolates the Bulk Generate verification path.
--
--   * Schedules with the SAME (duration + daily start + daily end) group
--     together and aggregate capacity into ONE slot per unique time window.
--     Allocation 1 and Allocation 2 intentionally share the 60min 09:00–12:00
--     window so their capacities merge into a single 200-seat slot per window;
--     the remaining allocations use distinct windows to stay unambiguous.
--
-- Expected result for Bulk Generate with selected dates {2026-10-01, 2026-10-02}
-- (2 dates; windows never cross the daily end-time, so trailing starts drop out):
--   A1 "Hall — Row 1 Block"  60min @ 09:00–12:00 (interval 15)  -> 2 windows/day
--      (09:00–10:00, 10:15–11:15; a third 11:30 start would end 12:30 > 12:00)
--   A2 "Hall — Row 2 Block"  60min @ 09:00–12:00 (interval 15)  -> shares the SAME
--      window signature as A1, so A1+A2 merge into ONE slot per window with
--      maxCapacity = 100 + 100 = 200  -> 2 windows/day  (4 slots total)
--   A3 "Lab — Practical"     90min @ 13:00–16:30 (no interval) -> 2 windows/day
--   A4 "Lab — Evaluation"    30min @ 09:00–11:30 (no interval) -> 5 windows/day
--   A5 "Auditorium — Full"   120min @ 10:00–14:00 (no interval) -> 2 windows/day
--   -> 11 slots per date, 22 slots for the two dates, maxCapacity 200/60/60/150,
--      booking_slot_allocations = 26, booking_slot_eligibilities = 130.
--
-- Re-running bulk-generate for the same dates is a no-op (totalGenerated 0,
-- totalSynced 22): the unique uq_booking_slot_window is honored; existing slot
-- opens_at/closes_at admin overrides are preserved on sync.
--
-- Booking Availability (Open At) is a datetime if the booking window may start
-- earlier than the Slot Date; every sample schedule opens on 2026-09-25 08:00
-- IST, which is strictly BEFORE every generated slot start, so no windows are
-- skipped (zero warnings). Reservations about "Open At not before start" apply
-- only to a schedule whose Open At lands on/after an early window on its day.
--
-- Reproducible: explicit stable ids (venue 1-3, allocation 1-5, schedule 1-5,
-- eligibility 1-25). Re-running this file first truncates the venue/booking
-- tables, so it is idempotent.
-- =============================================================================

SET FOREIGN_KEY_CHECKS = 0;

TRUNCATE TABLE student_bookings;
TRUNCATE TABLE booking_slot_eligibilities;
TRUNCATE TABLE booking_slot_allocations;
TRUNCATE TABLE booking_slots;
TRUNCATE TABLE allocation_eligibilities;
TRUNCATE TABLE allocation_schedules;
TRUNCATE TABLE venue_allocations;
TRUNCATE TABLE venues;

SET FOREIGN_KEY_CHECKS = 1;

-- ─── Venues ──────────────────────────────────────────────────────────────────
INSERT INTO venues (venue_id, name, physical_capacity, priority, enabled, created_at) VALUES
  (1, 'Main Examination Hall', 300, 1, 1, NOW(6)),
  (2, 'Computer Laboratory',   120, 2, 1, NOW(6)),
  (3, 'Seminar Auditorium',    200, 3, 1, NOW(6));

-- ─── Venue Allocations ──────────────────────────────────────────────────────
INSERT INTO venue_allocations (allocation_id, venue_id, name, capacity, priority, enabled, created_at) VALUES
  (1, 1, 'Hall — Row 1 Block',   100, 1, 1, NOW(6)),
  (2, 1, 'Hall — Row 2 Block',   100, 2, 1, NOW(6)),
  (3, 2, 'Lab — Practical Seats', 60, 1, 1, NOW(6)),
  (4, 2, 'Lab — Evaluation Seats', 60, 2, 1, NOW(6)),
  (5, 3, 'Auditorium — Full Block', 150, 1, 1, NOW(6));

-- ─── Allocation Schedules (date-less recurring templates) ──────────────────
INSERT INTO allocation_schedules
  (schedule_id, allocation_id, slot_duration_minutes, slot_interval_minutes,
   daily_start_time, daily_end_time, start_date, end_date,
   booking_opens_at, enabled, created_at) VALUES
  (1, 1, 60,  15, '09:00:00', '12:00:00', NULL, NULL, '2026-09-25 08:00:00', 1, NOW(6)),
  (2, 2, 60,  15, '09:00:00', '12:00:00', NULL, NULL, '2026-09-25 08:00:00', 1, NOW(6)),
  (3, 3, 90,   0, '13:00:00', '16:30:00', NULL, NULL, '2026-09-25 08:00:00', 1, NOW(6)),
  (4, 4, 30,   0, '09:00:00', '11:30:00', NULL, NULL, '2026-09-25 08:00:00', 1, NOW(6)),
  (5, 5, 120,  0, '10:00:00', '14:00:00', NULL, NULL, '2026-09-25 08:00:00', 1, NOW(6));

-- ─── Allocation Eligibilities (course → level → assessment coverage) ────────
-- Course 1 (Java Programming)      → allocation 1  (levels 11090-11094 / 6098-6102)
-- Course 2 (Python Fundamentals)   → allocation 2  (levels 11095-11099 / 6103-6107)
-- Course 3 (Data Structures)       → allocation 3  (levels 11100-11104 / 6108-6112)
-- Course 4 (Algorithms)            → allocation 4  (levels 11105-11109 / 6113-6117)
-- Course 5 (Database Management)   → allocation 5  (levels 11110-11114 / 6118-6122)
--
-- NOTE: every eligibility is bound to its specific assessment. The student
-- bookable-slots query (BookingSlotRepository.findBookableSlotsForAssessment)
-- filters `be.assessment.assessmentId = :assessmentId`, so leaving assessment_id
-- NULL would make the generated slots invisible to the booking flow.
INSERT INTO allocation_eligibilities (allocation_id, course_id, level_id, assessment_id, created_at) VALUES
  (1, 1, 11090, 6098, NOW(6)), (1, 1, 11091, 6099, NOW(6)), (1, 1, 11092, 6100, NOW(6)),
  (1, 1, 11093, 6101, NOW(6)), (1, 1, 11094, 6102, NOW(6)),
  (2, 2, 11095, 6103, NOW(6)), (2, 2, 11096, 6104, NOW(6)), (2, 2, 11097, 6105, NOW(6)),
  (2, 2, 11098, 6106, NOW(6)), (2, 2, 11099, 6107, NOW(6)),
  (3, 3, 11100, 6108, NOW(6)), (3, 3, 11101, 6109, NOW(6)), (3, 3, 11102, 6110, NOW(6)),
  (3, 3, 11103, 6111, NOW(6)), (3, 3, 11104, 6112, NOW(6)),
  (4, 4, 11105, 6113, NOW(6)), (4, 4, 11106, 6114, NOW(6)), (4, 4, 11107, 6115, NOW(6)),
  (4, 4, 11108, 6116, NOW(6)), (4, 4, 11109, 6117, NOW(6)),
  (5, 5, 11110, 6118, NOW(6)), (5, 5, 11111, 6119, NOW(6)), (5, 5, 11112, 6120, NOW(6)),
  (5, 5, 11113, 6121, NOW(6)), (5, 5, 11114, 6122, NOW(6));