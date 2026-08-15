-- V015: Correct the assessment_slots unique key and stop clobbering pass_marks.
--
-- NOTE: V008 (per-student UNIQUE(assessment_id, student_id)) was never shipped in
--      sql/migrations/ (the migrations start at V001; there is no V008 file). This
--      migration is kept for environments where an old per-student key exists under
--      the name uq_assessment_slots_assessment_student. The intended constraint
--      (matching AssessmentSlot entity, which uses
--      uniqueConstraints = {assessment_id, slot_date, slot_index}) is that a given
--      SLOT WINDOW can only be occupied once, NOT that a student can only ever have
--      one slot. We drop the per-student key so re-booking (and re-attempts) work.
--      Later, V023 supersedes the window-only key with a per-student-per-window
--      UNIQUE (assessment_id, slot_date, slot_index, student_id) so multiple
--      students can book the same window.
--
-- M12: V014 unconditionally rewrote pass_marks=50 -> 100, clobbering instructor-set
--      values. We only want the DEFAULT to be 100; an instructor's explicit 50 stays.
--
-- Run manually:
--   mysql -u root -p learning_assessment_portal < sql/migrations/V015__fix_booking_unique_key_and_pass_marks.sql

-- 1) Drop the erroneous per-student unique key (harmless no-op if already absent).
SET @key_name := (SELECT CONSTRAINT_NAME
                  FROM information_schema.STATISTICS
                  WHERE table_schema = DATABASE()
                    AND table_name = 'assessment_slots'
                    AND index_name = 'uq_assessment_slots_assessment_student'
                  LIMIT 1);
SET @drop_sql = IF(@key_name IS NOT NULL,
                   'ALTER TABLE assessment_slots DROP INDEX uq_assessment_slots_assessment_student',
                   'SELECT 1');
PREPARE stmt FROM @drop_sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2) Ensure the window-uniqueness key exists (idempotent). This mirrors the entity
--    uniqueConstraints = {"assessment_id", "slot_date", "slot_index"}.
SET @window_key_exists = (
    SELECT COUNT(*)
    FROM information_schema.STATISTICS
    WHERE table_schema = DATABASE()
      AND table_name = 'assessment_slots'
      AND index_name = 'uq_assessment_slots_assessment_slot')
;
SET @add_sql = IF(@window_key_exists = 0,
    'ALTER TABLE assessment_slots ADD UNIQUE KEY uq_assessment_slots_assessment_slot (assessment_id, slot_date, slot_index)',
    'SELECT 1');
PREPARE stmt FROM @add_sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 3) pass_marks: keep the 100 DEFAULT (V012/V014) but DO NOT rewrite 50 -> 100.
--    Fix NULL/<=0 to the sane 100 default; leave deliberate instructor values.
ALTER TABLE assessments MODIFY COLUMN pass_marks INT NOT NULL DEFAULT 100;
UPDATE assessments SET pass_marks = 100 WHERE pass_marks IS NULL OR pass_marks <= 0;