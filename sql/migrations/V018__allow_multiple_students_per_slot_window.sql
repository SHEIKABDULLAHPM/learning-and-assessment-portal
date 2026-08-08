-- Allow multiple students per time-slot window.
-- The assessment_slots (assessment_id, slot_date, slot_index) unique index is
-- removed so many students can book the same window. AssessmentService now
-- enforces per-window capacity via bookedCount < totalSlots instead.
-- NOTE: the unique index also backs the FK on assessment_id, so a plain
-- non-unique index (idx_assessment_slots_assessment_id) must be created first.

ALTER TABLE assessment_slots ADD INDEX idx_assessment_slots_assessment_id (assessment_id);

-- MySQL 8 does not support DROP INDEX IF EXISTS; drop by the auto-generated name
ALTER TABLE assessment_slots DROP INDEX UKq385apeho63ejlvu1kdjujc2o;