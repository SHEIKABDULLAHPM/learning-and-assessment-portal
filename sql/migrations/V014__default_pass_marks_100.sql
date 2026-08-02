-- Default pass percentage is now 100% (was 50%). Assessments are marked
-- PASSED only when the student scores >= pass_marks; everything else is FAIL.
-- Run manually against your MySQL database, or switch to ddl-auto=update temporarily.
--
-- Usage:
--   mysql -u root -p learning_assessment_portal < sql/migrations/V014__default_pass_marks_100.sql

ALTER TABLE assessments MODIFY COLUMN pass_marks INT NOT NULL DEFAULT 100;

-- Bring assessments created with a NULL/absent/0 value up to the new 100% default so
-- no assessment silently passes below 100%. NOTE: an instructor-set pass_marks (e.g.
-- a deliberate 50) is left untouched — see V015 for the corrected, non-destructive version.
UPDATE assessments SET pass_marks = 100 WHERE pass_marks IS NULL OR pass_marks <= 0;
