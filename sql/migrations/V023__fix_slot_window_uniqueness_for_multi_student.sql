-- V023: Fix the assessment_slots unique key so many students can book the same
--       time-slot window (the previous UNIQUE(assessment_id, slot_date,
--       slot_index) allowed only ONE booking per window, so the second student
--       hit a duplicate-key 500 — surfaced as "Unexpected server error").
--
-- New model:
--   * UNIQUE (assessment_id, slot_date, slot_index, student_id) — one booking
--     per student per window (race-safe), many students per window.
--   * A plain index on assessment_id still backs the FK after the unique key
--     (which previously doubled as the FK index) is dropped.
--
-- Idempotent: safe to re-run.
--
-- 1) Ensure the FK backing index exists (add before dropping the unique key).
SET @idx_exists := (SELECT COUNT(*) FROM information_schema.STATISTICS
                    WHERE table_schema = DATABASE()
                      AND table_name = 'assessment_slots'
                      AND index_name = 'idx_assessment_slots_assessment_id');
SET @sql1 := IF(@idx_exists = 0,
    'ALTER TABLE assessment_slots ADD INDEX idx_assessment_slots_assessment_id (assessment_id)',
    'SELECT 1');
PREPARE stmt1 FROM @sql1; EXECUTE stmt1; DEALLOCATE PREPARE stmt1;

-- 2) Drop the old window-only unique key if still present.
SET @old_exists := (SELECT COUNT(*) FROM information_schema.STATISTICS
                    WHERE table_schema = DATABASE()
                      AND table_name = 'assessment_slots'
                      AND index_name = 'UKq385apeho63ejlvu1kdjujc2o');
SET @sql2 := IF(@old_exists > 0,
    'ALTER TABLE assessment_slots DROP INDEX UKq385apeho63ejlvu1kdjujc2o',
    'SELECT 1');
PREPARE stmt2 FROM @sql2; EXECUTE stmt2; DEALLOCATE PREPARE stmt2;

-- 3) Add the per-student-per-window unique key if absent.
SET @new_exists := (SELECT COUNT(*) FROM information_schema.STATISTICS
                    WHERE table_schema = DATABASE()
                      AND table_name = 'assessment_slots'
                      AND index_name = 'uq_slot_student_window');
SET @sql3 := IF(@new_exists = 0,
    'ALTER TABLE assessment_slots ADD UNIQUE KEY uq_slot_student_window (assessment_id, slot_date, slot_index, student_id)',
    'SELECT 1');
PREPARE stmt3 FROM @sql3; EXECUTE stmt3; DEALLOCATE PREPARE stmt3;
