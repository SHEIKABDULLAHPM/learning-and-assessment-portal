-- ============================================================================
-- V083: break the circular FK between assessment_results and assessment_attempts
-- ============================================================================
-- Background
-- ----------
-- Two FKs point at each other:
--
--     assessment_results.attempt_id  -> assessment_attempts.attempt_id
--     assessment_attempts.result_id  -> assessment_results.result_id
--
-- Both are NO ACTION, and nothing in the code ever nulls either side. That
-- makes the pair un-deletable in ANY order: deleting a result first trips the
-- attempt's back-pointer, and deleting the attempts first trips the result's
-- attempt pointer.
--
-- The concrete symptom: DELETE /api/assessments/{id} fails with HTTP 400
-- ("Invalid data - a value is too long or violates a data constraint") on
-- error code 1451 for every assessment that has a graded attempt whose
-- attempt.result_id back-pointer is populated. The same inversion exists in
-- CourseService.deleteCourse, and AdminController.deleteUser never deleted
-- attempts at all.
--
-- Why this migration
-- ------------------
-- ON DELETE SET NULL makes the database do what the delete sites already
-- have to do by hand, and it is strictly weaker than NO ACTION, so it cannot
-- introduce a new failure. The ATTEMPT stays: it is the permanent per-try
-- audit record (attempt number, cycle, parent chain, frozen question set,
-- device hash, timestamps). Only the transient pointer between the two rows
-- is cleared, exactly as V081 did for assessment_attempts.booking_id.
--
-- The delete sites are ALSO fixed in code (the back-pointers are nulled
-- before the bulk deletes) so the cascade works on a database where this
-- migration has not been applied yet.
--
-- Idempotent: re-running is a no-op.

SET @db = DATABASE();

-- ---------------------------------------------------------------------------
-- 1. assessment_attempts.result_id  ->  assessment_results.result_id
-- ---------------------------------------------------------------------------
SET @fk_attempt_result = (
    SELECT rc.CONSTRAINT_NAME
    FROM information_schema.REFERENTIAL_CONSTRAINTS rc
    JOIN information_schema.KEY_COLUMN_USAGE kcu
      ON kcu.CONSTRAINT_NAME = rc.CONSTRAINT_NAME
     AND kcu.CONSTRAINT_SCHEMA = rc.CONSTRAINT_SCHEMA
    WHERE rc.CONSTRAINT_SCHEMA = @db
      AND rc.TABLE_NAME = 'assessment_attempts'
      AND kcu.COLUMN_NAME = 'result_id'
    LIMIT 1
);

SET @rule = (
    SELECT rc.DELETE_RULE
    FROM information_schema.REFERENTIAL_CONSTRAINTS rc
    WHERE rc.CONSTRAINT_SCHEMA = @db
      AND rc.CONSTRAINT_NAME = @fk_attempt_result
);

SET @do = IF(@fk_attempt_result IS NULL OR @rule = 'SET NULL', 'SELECT 1',
    CONCAT('ALTER TABLE assessment_attempts DROP FOREIGN KEY `', @fk_attempt_result, '`'));

PREPARE stmt FROM @do;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @do2 = IF(@fk_attempt_result IS NULL OR @rule = 'SET NULL', 'SELECT 1',
    CONCAT('ALTER TABLE assessment_attempts ADD CONSTRAINT `', @fk_attempt_result,
           '` FOREIGN KEY (result_id) REFERENCES assessment_results(result_id) ON DELETE SET NULL'));

PREPARE stmt2 FROM @do2;
EXECUTE stmt2;
DEALLOCATE PREPARE stmt2;

-- ---------------------------------------------------------------------------
-- 2. assessment_results.attempt_id  ->  assessment_attempts.attempt_id
-- ---------------------------------------------------------------------------
SET @fk_result_attempt = (
    SELECT rc.CONSTRAINT_NAME
    FROM information_schema.REFERENTIAL_CONSTRAINTS rc
    JOIN information_schema.KEY_COLUMN_USAGE kcu
      ON kcu.CONSTRAINT_NAME = rc.CONSTRAINT_NAME
     AND kcu.CONSTRAINT_SCHEMA = rc.CONSTRAINT_SCHEMA
    WHERE rc.CONSTRAINT_SCHEMA = @db
      AND rc.TABLE_NAME = 'assessment_results'
      AND kcu.COLUMN_NAME = 'attempt_id'
    LIMIT 1
);

SET @rule2 = (
    SELECT rc.DELETE_RULE
    FROM information_schema.REFERENTIAL_CONSTRAINTS rc
    WHERE rc.CONSTRAINT_SCHEMA = @db
      AND rc.CONSTRAINT_NAME = @fk_result_attempt
);

SET @do3 = IF(@fk_result_attempt IS NULL OR @rule2 = 'SET NULL', 'SELECT 1',
    CONCAT('ALTER TABLE assessment_results DROP FOREIGN KEY `', @fk_result_attempt, '`'));

PREPARE stmt3 FROM @do3;
EXECUTE stmt3;
DEALLOCATE PREPARE stmt3;

SET @do4 = IF(@fk_result_attempt IS NULL OR @rule2 = 'SET NULL', 'SELECT 1',
    CONCAT('ALTER TABLE assessment_results ADD CONSTRAINT `', @fk_result_attempt,
           '` FOREIGN KEY (attempt_id) REFERENCES assessment_attempts(attempt_id) ON DELETE SET NULL'));

PREPARE stmt4 FROM @do4;
EXECUTE stmt4;
DEALLOCATE PREPARE stmt4;
