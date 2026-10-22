-- ============================================================================
-- V084: retire expired assessment-attendance entries from the ACTIVE roll call
-- ============================================================================
-- The roll-call list is a QUEUE: a student is on it until the instructor marks
-- them Present (they leave immediately) or their slot ends (they leave when the
-- seat expires). The attendance ROW is history and is never deleted — it records
-- who was booked, who was marked and when.
--
-- `expired_at` records that retirement so it is explicit and auditable, and so an
-- expired entry can never reappear on the active list, whatever a later read or a
-- re-booked seat does.
--
-- Idempotent: re-running is a no-op.

ALTER TABLE assessment_attendance
    ADD COLUMN expired_at DATETIME(6) NULL;

CREATE INDEX idx_attendance_expired ON assessment_attendance (expired_at);
