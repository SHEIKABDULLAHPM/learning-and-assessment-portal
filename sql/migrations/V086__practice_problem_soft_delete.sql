-- ============================================================================
-- V086: Soft delete for the platform-global practice-problem library
-- ============================================================================
-- Background
-- ----------
-- `practice_problems` has no owner column and no course scope, so the library is
-- shared platform-wide. `DELETE /api/practice-problems/{id}` therefore removed another
-- instructor's (and every cohort's) student work: `deleteProblem` ran
-- `practice_submissions.deleteByProblem_ProblemId(...)` before deleting the problem.
--
-- `practice_submissions` is student-owned work product (source code, score, passed /
-- total test cases, timing), not instructor-owned metadata, so removing a catalogue
-- entry must never destroy it.
--
-- This migration adds the soft-delete flag the service now uses. An archived problem
-- disappears from every listing and is no longer runnable, while the problem row, its
-- test cases and every practice submission are preserved.
--
-- Idempotent: re-running is a no-op.

SET @db = DATABASE();

-- ---------------------------------------------------------------------------
-- 1. practice_problems.archived
-- ---------------------------------------------------------------------------
SET @has_archived = (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = @db
      AND TABLE_NAME = 'practice_problems'
      AND COLUMN_NAME = 'archived'
);

SET @ddl = IF(@has_archived > 0, 'SELECT 1',
    'ALTER TABLE practice_problems ADD COLUMN archived BIT(1) NOT NULL DEFAULT 0');

PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 2. index for the archived-aware catalogue queries
-- ---------------------------------------------------------------------------
SET @has_index = (
    SELECT COUNT(*)
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = @db
      AND TABLE_NAME = 'practice_problems'
      AND INDEX_NAME = 'idx_practice_problem_archived'
);

SET @ddl2 = IF(@has_index > 0, 'SELECT 1',
    'CREATE INDEX idx_practice_problem_archived ON practice_problems (archived, is_published)');

PREPARE stmt2 FROM @ddl2;
EXECUTE stmt2;
DEALLOCATE PREPARE stmt2;
