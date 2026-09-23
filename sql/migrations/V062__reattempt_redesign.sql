-- V062: Reattempt/Override structural redesign (per-cycle attempt model).
--
-- 1) DROP the reattempt-approval flow end to end. The `reattempt_requests`
--    table (student PENDING request -> instructor APPROVED/REJECTED review) is
--    fully removed: reattempt eligibility is now AUTOMATIC (the school-level
--    per-cycle attempt cap `course_levels.attempt_limit` re-opens on failure,
--    and when the per-cycle cap is reached the level's LEARNING + QUIZ are
--    auto-reset for a fresh cycle — no instructor approval step exists).
--
-- 2) ADD per-cycle vs total attempt counters to `level_progress` so the
--    per-cycle max is persisted, audited and race-safe, and tag each
--    `assessment_attempts` row with the cycle it belongs to (`attempt_cycle`);
--    backfill existing counters from the real attempt rows.
--
-- Safe on fresh installs (idempotent guards resolve by column existence; the
-- table drop is a no-op when the table is absent).

-- 1. Drop the reattempt-requests table (idempotent).
DROP TABLE IF EXISTS reattempt_requests;

-- 1b. Drop the now-removed `requires_approval` toggle from course_levels (the
-- approval step is gone; reattempts are automatic per cycle). Idempotent.
SET @c0 = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course_levels' AND COLUMN_NAME = 'requires_approval');
SET @sql0 = IF(@c0 > 0,
    'ALTER TABLE course_levels DROP COLUMN requires_approval',
    'SELECT 1');
PREPARE stmt0 FROM @sql0; EXECUTE stmt0; DEALLOCATE PREPARE stmt0;

-- 2. level_progress: per-cycle + total attempt counters.
SET @c1 = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'level_progress' AND COLUMN_NAME = 'current_attempt_cycle');
SET @sql1 = IF(@c1 = 0,
    'ALTER TABLE level_progress ADD COLUMN current_attempt_cycle INT NOT NULL DEFAULT 1',
    'SELECT 1');
PREPARE stmt1 FROM @sql1; EXECUTE stmt1; DEALLOCATE PREPARE stmt1;

SET @c2 = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'level_progress' AND COLUMN_NAME = 'current_cycle_attempt_count');
SET @sql2 = IF(@c2 = 0,
    'ALTER TABLE level_progress ADD COLUMN current_cycle_attempt_count INT NOT NULL DEFAULT 0',
    'SELECT 1');
PREPARE stmt2 FROM @sql2; EXECUTE stmt2; DEALLOCATE PREPARE stmt2;

SET @c3 = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'level_progress' AND COLUMN_NAME = 'total_attempt_count');
SET @sql3 = IF(@c3 = 0,
    'ALTER TABLE level_progress ADD COLUMN total_attempt_count INT NOT NULL DEFAULT 0',
    'SELECT 1');
PREPARE stmt3 FROM @sql3; EXECUTE stmt3; DEALLOCATE PREPARE stmt3;

-- 3. assessment_attempts: the attempt cycle it belongs to (1 = first cycle).
SET @c4 = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_attempts' AND COLUMN_NAME = 'attempt_cycle');
SET @sql4 = IF(@c4 = 0,
    'ALTER TABLE assessment_attempts ADD COLUMN attempt_cycle INT NOT NULL DEFAULT 1',
    'SELECT 1');
PREPARE stmt4 FROM @sql4; EXECUTE stmt4; DEALLOCATE PREPARE stmt4;

-- 4. Backfill the existing counters from the real attempt rows of each level's
--    assessments (idempotent; totals are never recomputed again after this).
UPDATE level_progress lp
LEFT JOIN (
    SELECT a.student_id, asm.level_id, COUNT(*) AS total
    FROM assessment_attempts a
    JOIN assessments asm ON asm.assessment_id = a.assessment_id
    WHERE asm.level_id IS NOT NULL
    GROUP BY a.student_id, asm.level_id
) x ON x.student_id = lp.student_id AND x.level_id = lp.level_id
LEFT JOIN course_levels cl ON cl.level_id = lp.level_id
SET lp.current_attempt_cycle = 1,
    lp.total_attempt_count = COALESCE(x.total, 0),
    lp.current_cycle_attempt_count =
        CASE
            WHEN cl.attempt_limit IS NULL OR cl.attempt_limit < 1 THEN COALESCE(x.total, 0)
            ELSE LEAST(COALESCE(x.total, 0), cl.attempt_limit)
        END;