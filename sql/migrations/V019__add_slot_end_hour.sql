-- Add slot_end_hour to cap the daily slot range.
-- Slot schedule is generated from slot_start_hour up to (but not including)
-- slot_end_hour. Default 18 => slots run 09:00 - 18:00.

ALTER TABLE assessments ADD COLUMN slot_end_hour INT NOT NULL DEFAULT 18;
ALTER TABLE assessments MODIFY COLUMN slot_end_hour INT NOT NULL DEFAULT 18;