-- V041: Add opens_at column to booking_slots.
-- Each slot has an opening time: before this datetime the slot is hidden from
-- students.  Default to start_datetime for existing rows so they stay visible.
ALTER TABLE booking_slots
    ADD COLUMN opens_at DATETIME NULL;

-- Back-fill existing rows: treat already-created slots as immediately open.
UPDATE booking_slots SET opens_at = start_datetime WHERE opens_at IS NULL;

ALTER TABLE booking_slots
    MODIFY COLUMN opens_at DATETIME NOT NULL;

ALTER TABLE booking_slots
    ADD INDEX idx_bs_opens_at (opens_at);
