-- V067 — restore the unique key on assessment attempt numbering.
--
-- V035 declared UNIQUE KEY uq_attempt (assessment_id, student_id, attempt_number)
-- inside its CREATE TABLE, but the live schema was created before that declaration,
-- so existing installs never received it. Without the constraint two bookings that
-- race (or a retried booking) can persist the same attempt_number for one
-- (assessment, student) pair. findTopBy...OrderByAttemptNumberDesc — used to chain
-- parent_attempt_id — then becomes non-deterministic and a reattempt can inherit the
-- wrong lineage, breaking history preservation.
--
-- Idempotent: the index is added only when absent, and the statement is skipped when
-- legacy duplicate rows would make the ALTER fail. Check for duplicates first:
--
--   SELECT assessment_id, student_id, attempt_number, COUNT(*) c
--   FROM assessment_attempts
--   GROUP BY assessment_id, student_id, attempt_number
--   HAVING c > 1;
--
SET @idx_exists := (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME   = 'assessment_attempts'
      AND INDEX_NAME   = 'uq_attempt'
);

SET @dupes := (
    SELECT COUNT(*) FROM (
        SELECT 1 FROM assessment_attempts
        GROUP BY assessment_id, student_id, attempt_number
        HAVING COUNT(*) > 1
    ) d
);

SET @sql := IF(
    @idx_exists > 0 OR @dupes > 0,
    'DO 0',
    'ALTER TABLE assessment_attempts
       ADD UNIQUE INDEX uq_attempt (assessment_id, student_id, attempt_number)'
);

PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
