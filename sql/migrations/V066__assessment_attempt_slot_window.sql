-- V066: Snapshot the booking-slot window onto the IMMUTABLE attempt record.
--
-- Background: `student_bookings` (and the `booking_slots` it points at) are
-- transient by design. The booking retention sweep (V065) removes EXPIRED slots
-- together with their student bookings, and assessment/course deletion cascades
-- remove the rest. The historical timeline (the window the student actually sat
-- the exam) therefore disappeared from the instructor report and from the
-- booked-students view as soon as retention kicked in — the report silently
-- started reporting the assessment's generic `scheduled_at`, or nothing at all.
--
-- `assessment_attempts` is the per-attempt audit trail and is never cascaded away,
-- so it is the right home for the window. `deadline_at` already stores the slot
-- END (it is the hard submission deadline); this migration adds the matching
-- START. Once present, every report/timeline path can read the exact window the
-- student was given without depending on a booking row that may no longer exist.
--
-- The backfill fills the column for every attempt whose booking/slot is still
-- present, so historical rows become accurate without a data-loss window. It is
-- deliberately best-effort: an attempt whose booking was already purged keeps a
-- NULL start and the readers fall back to `deadline_at - duration`.
--
-- Idempotent: only adds the column when missing, and the backfill is a no-op on
-- a second run (safe on fresh installs and on an already-migrated database).

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_attempts' AND COLUMN_NAME = 'slot_start_at');

SET @sql = IF(@col = 0,
    'ALTER TABLE assessment_attempts ADD COLUMN slot_start_at DATETIME NULL AFTER booked_at',
    'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- Backfill from the still-present booking rows (deadline_at is already the slot
-- end, so only the start has to be recovered).
--
-- The match is NOT on `booked_at`: the booking row and the attempt are timestamped
-- by two separate `now()` reads, so they agree only when the whole booking flow
-- finishes inside the same second — unreliable under lock contention.
--
-- Instead the booking is chosen deterministically for each attempt:
--   1. prefer a slot whose END is exactly the attempt's recorded `deadline_at`
--      (a verbatim copy of `booking_slots.end_datetime`, so it identifies the slot);
--   2. then a slot whose window length matches the assessment duration (breaks the
--      tie when two different slots share an end time, e.g. a 60-min and a 90-min
--      lane both finishing at 10:00);
--   3. then the booking closest in time to the attempt; newest booking wins a tie.
-- `student_bookings` is not the update target, so this is a legal correlated
-- subquery.
UPDATE assessment_attempts a
JOIN student_bookings b
  ON b.booking_id = (
        SELECT b2.booking_id
        FROM student_bookings b2
        JOIN booking_slots s2 ON s2.slot_id = b2.slot_id
        WHERE b2.student_id = a.student_id
          AND b2.assessment_id = a.assessment_id
          AND s2.start_datetime IS NOT NULL
        ORDER BY
          (s2.end_datetime <=> a.deadline_at) DESC,
          (TIMESTAMPDIFF(MINUTE, s2.start_datetime, s2.end_datetime) = (
                SELECT a2.duration_minutes FROM assessments a2 WHERE a2.assessment_id = a.assessment_id
           )) DESC,
          ABS(TIMESTAMPDIFF(SECOND, b2.booked_at, a.booked_at)) ASC,
          b2.booked_at DESC
        LIMIT 1
  )
JOIN booking_slots s
  ON s.slot_id = b.slot_id
SET a.slot_start_at = s.start_datetime
WHERE a.slot_start_at IS NULL
  AND s.start_datetime IS NOT NULL;
