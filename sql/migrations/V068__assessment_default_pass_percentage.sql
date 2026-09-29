-- V068: Stop defaulting the assessment passing criterion to a perfect score.
--
-- assessments.pass_marks is a PERCENTAGE (0-100) of the total marks, not an
-- absolute mark value. It was introduced with DEFAULT 100 (V012) and V014 then
-- rewrote every row to 100. A 100% criterion means the absolute passing marks
-- always equal the total marks, so an assessment whose instructor never touched
-- the passing criteria silently required a perfect score.
--
-- This migration only changes the COLUMN DEFAULT used when a row is inserted
-- without an explicit pass_marks value. It deliberately does NOT touch any
-- existing row: an instructor-configured pass_marks (e.g. the seeded 60) is
-- real configuration and must be preserved. 50% matches the convention already
-- used by quizzes.passing_percentage (V-default 50.0).
--
-- Apply manually (ddl-auto=validate runs before the runtime guard):
--   docker exec -i lap-mysql env MYSQL_PWD=rootpass123 mysql -uroot \
--     learning_and_assessment_portal < sql/migrations/V068__assessment_default_pass_percentage.sql
--
-- Idempotent: re-running is a no-op once the default is already 50.

SET @col_default := (
    SELECT COLUMN_DEFAULT
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'assessments'
      AND COLUMN_NAME = 'pass_marks'
);

SET @sql := IF(@col_default = '50', 'DO 0',
    'ALTER TABLE assessments MODIFY COLUMN pass_marks INT NOT NULL DEFAULT 50');

PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
