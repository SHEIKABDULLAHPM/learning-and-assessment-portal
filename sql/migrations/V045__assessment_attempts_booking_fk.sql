-- V045: Update assessment_attempts to reference student_bookings instead of assessment_slots.
-- Migrates existing slot references to the new booking system where possible.

-- Add booking_id column first.
ALTER TABLE assessment_attempts ADD COLUMN booking_id BIGINT NULL;

-- Migrate existing references: map assessment_attempts.slot_id to student_bookings.booking_id
-- where a matching student booking exists.
UPDATE assessment_attempts aa
JOIN student_bookings sb ON sb.assessment_id = aa.assessment_id
    AND sb.student_id = aa.student_id
    AND sb.status IN ('BOOKED', 'CONFIRMED', 'CHECKED_IN', 'IN_PROGRESS')
SET aa.booking_id = sb.booking_id
WHERE aa.slot_id IS NOT NULL AND aa.booking_id IS NULL;

-- Add the foreign key constraint.
ALTER TABLE assessment_attempts
    ADD CONSTRAINT fk_attempt_booking FOREIGN KEY (booking_id) REFERENCES student_bookings(booking_id) ON DELETE SET NULL;

-- Add index for efficient lookups.
CREATE INDEX idx_attempt_booking ON assessment_attempts(booking_id);

-- Note: We keep the old slot_id column for backward compatibility with historical data.
-- It will no longer be populated for new bookings.
