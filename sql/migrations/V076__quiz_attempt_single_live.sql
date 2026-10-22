-- ============================================================================
-- V076: enforce a single live (unsubmitted) quiz attempt per (student, quiz)
-- ============================================================================
-- Opening a quiz is a GET request, so it is trivially triggered twice (double
-- click, two browser tabs, a retrying client). Two concurrent starts each find
-- "no live attempt" and each create one, leaving the student with TWO live
-- attempts carrying DIFFERENT frozen question sets — one of them orphaned
-- forever.
--
-- The application now serialises attempt creation per (student, quiz) with a
-- lock that is released after the transaction commits. This migration makes the
-- same invariant durable in the database, so it also holds across restarts and
-- (should the deployment ever scale out) across instances.
--
-- `live_marker` is a STORED generated column:
--     1    while the attempt is unsubmitted (live)
--     NULL once it has been submitted
-- MySQL does not compare NULLs in a unique index, so submitted attempts are
-- unconstrained while live ones are limited to exactly one per (user, quiz).
--
-- Idempotent: re-running is a no-op.

-- 1. Close any pre-existing duplicates, keeping the NEWEST attempt live.
--    A unique index cannot be created while duplicates exist.
UPDATE quizattempts a
JOIN (
    SELECT attempt_id FROM (
        SELECT attempt_id,
               ROW_NUMBER() OVER (
                   PARTITION BY user_id, quiz_id
                   ORDER BY attempt_date DESC, attempt_id DESC
               ) AS rn
        FROM quizattempts
        WHERE submitted_at IS NULL
    ) ranked
    WHERE ranked.rn > 1
) older ON older.attempt_id = a.attempt_id
SET a.submitted_at = COALESCE(a.deadline_at, NOW())
WHERE a.submitted_at IS NULL;

-- 2. The generated marker column.
ALTER TABLE quizattempts
    ADD COLUMN live_marker TINYINT
        GENERATED ALWAYS AS (IF(submitted_at IS NULL, 1, NULL)) STORED;

-- 3. The uniqueness guarantee.
CREATE UNIQUE INDEX uq_quizattempt_live
    ON quizattempts (user_id, quiz_id, live_marker);
