-- V048: Add configurable break/interval to slot schedules.
-- The gap (minutes) between the end of one slot and the start of the next.
ALTER TABLE allocation_schedules
    ADD COLUMN slot_interval_minutes INT NOT NULL DEFAULT 0 AFTER slot_duration_minutes;