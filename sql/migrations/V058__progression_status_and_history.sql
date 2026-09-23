-- V058: Canonical Student Progression Status + Audit History
--
-- Introduces the unified Student Management / course-level progression model:
--   1. level_progress.progress_status  — canonical CLEARED / NOT_CLEARED / BLOCKED
--      (LOCKED is a derived access state and is NEVER persisted here).
--   2. student_level_status_history    — immutable audit trail of every progression
--      status change (source: ASSESSMENT / PROCTORING / ADMIN / SYSTEM).
--
-- Existing data is preserved. Rows already COMPLETED via the legacy level_status
-- (final level passed) are backfilled to CLEARED so existing completions are not
-- regressed; everything else stays NOT_CLEARED until a real progression event.
--
-- Run manually against the live database:
--   mysql -u root -p learning_assessment_portal < sql/migrations/V058__progression_status_and_history.sql

-- ============================================================
-- 1. level_progress.progress_status
-- ============================================================
ALTER TABLE level_progress ADD COLUMN progress_status VARCHAR(20) NOT NULL DEFAULT 'NOT_CLEARED';

-- Backfill: legacy COMPLETED level rows were a genuine clear (final-level pass OR
-- completed level) — map them to CLEARED rather than leaving them NOT_CLEARED.
UPDATE level_progress
SET progress_status = 'CLEARED',
    updated_at      = COALESCE(updated_at, NOW())
WHERE level_status = 'COMPLETED';

-- Index for the Admin student-management list filters (status + course scoping).
CREATE INDEX idx_lp_progress_status ON level_progress (course_id, progress_status);

-- ============================================================
-- 2. student_level_status_history (immutable audit trail)
-- ============================================================
CREATE TABLE IF NOT EXISTS student_level_status_history (
    history_id       BIGINT NOT NULL AUTO_INCREMENT,
    student_id       INT NOT NULL,
    course_id        INT NOT NULL,
    level_id         BIGINT NOT NULL,
    previous_status  VARCHAR(20) NULL,
    new_status       VARCHAR(20) NOT NULL,
    change_source    VARCHAR(20) NOT NULL,
    changed_by       INT NULL,
    reason           TEXT NULL,
    created_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

    PRIMARY KEY (history_id),
    KEY idx_slsh_student (student_id),
    KEY idx_slsh_course (course_id),
    KEY idx_slsh_level (level_id),
    KEY idx_slsh_status (new_status),
    CONSTRAINT fk_slsh_student FOREIGN KEY (student_id) REFERENCES users (user_id) ON DELETE CASCADE,
    CONSTRAINT fk_slsh_course  FOREIGN KEY (course_id)  REFERENCES courses (course_id)  ON DELETE CASCADE,
    CONSTRAINT fk_slsh_level   FOREIGN KEY (level_id)   REFERENCES course_levels (level_id) ON DELETE CASCADE,
    CONSTRAINT fk_slsh_changed FOREIGN KEY (changed_by) REFERENCES users (user_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;