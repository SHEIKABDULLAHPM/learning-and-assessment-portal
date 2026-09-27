-- V069: Per-section assessment settings.
--
-- A multi-section assessment is ONE assessment containing MULTIPLE INDEPENDENTLY
-- CONFIGURED SECTIONS. Until now every setting (marks, negative marking, questions
-- per attempt, time limit, passing criteria, randomization) existed only on the
-- assessment, so all sections shared one global configuration.
--
-- This migration adds the missing per-section settings as NULLABLE columns.
-- NULL means "inherit the assessment-level value", so:
--   * single-section assessments behave EXACTLY as before (zero behavior change),
--   * each section can be configured independently,
--   * an existing section keeps inheriting until someone overrides it.
--
-- Existing per-section structural columns (display_order, navigation_mode, enabled,
-- category_id, type_id) are already correct and are not touched here.

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
          WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_sections'
            AND COLUMN_NAME = 'max_marks');
SET @sql = IF(@c = 0, 'ALTER TABLE assessment_sections ADD COLUMN max_marks DOUBLE NULL', 'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
          WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_sections'
            AND COLUMN_NAME = 'negative_marking');
SET @sql = IF(@c = 0, 'ALTER TABLE assessment_sections ADD COLUMN negative_marking DOUBLE NULL', 'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
          WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_sections'
            AND COLUMN_NAME = 'questions_per_attempt');
SET @sql = IF(@c = 0, 'ALTER TABLE assessment_sections ADD COLUMN questions_per_attempt INT NULL', 'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
          WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_sections'
            AND COLUMN_NAME = 'time_limit_minutes');
SET @sql = IF(@c = 0, 'ALTER TABLE assessment_sections ADD COLUMN time_limit_minutes INT NULL', 'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
          WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_sections'
            AND COLUMN_NAME = 'pass_marks');
SET @sql = IF(@c = 0, 'ALTER TABLE assessment_sections ADD COLUMN pass_marks DOUBLE NULL', 'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
          WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_sections'
            AND COLUMN_NAME = 'question_randomization_enabled');
SET @sql = IF(@c = 0, 'ALTER TABLE assessment_sections ADD COLUMN question_randomization_enabled BOOLEAN NULL', 'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
          WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_sections'
            AND COLUMN_NAME = 'available_from');
SET @sql = IF(@c = 0, 'ALTER TABLE assessment_sections ADD COLUMN available_from DATETIME NULL', 'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
          WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_sections'
            AND COLUMN_NAME = 'available_to');
SET @sql = IF(@c = 0, 'ALTER TABLE assessment_sections ADD COLUMN available_to DATETIME NULL', 'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;
