-- Add instructor-controlled result settings to assessments and a published
-- flag to assessment_results (for delayed result release).
-- Run manually against your MySQL database, or switch to ddl-auto=update temporarily.
--
-- Usage:
--   mysql -u root -p learning_assessment_portal < sql/migrations/V012__add_assessment_result_settings.sql

ALTER TABLE assessments
  ADD COLUMN pass_marks INT NOT NULL DEFAULT 100,
  ADD COLUMN attempt_limit INT NULL,
  ADD COLUMN result_visibility VARCHAR(20) NOT NULL DEFAULT 'IMMEDIATE',
  ADD COLUMN show_proctoring_info BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN show_detailed_result BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE assessment_results
  ADD COLUMN published BOOLEAN NOT NULL DEFAULT TRUE;
