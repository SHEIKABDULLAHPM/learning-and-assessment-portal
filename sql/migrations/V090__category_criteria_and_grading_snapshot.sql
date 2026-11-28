-- V090: category-wise passing criteria + immutable grading snapshots.
--
-- Two independent pieces, both additive:
--
-- 1. `assessment_category_criteria` — the instructor's per-CATEGORY passing percentage
--    (Coding / MCQ / Linux / any admin-defined category). Category gating is OPT-IN: an
--    assessment with no rows keeps the historical overall rule (percentage >= pass_marks).
--    The moment a REQUIRED row exists the paper is graded per category and the overall
--    verdict requires every required category to pass.
--
--    Configuration only — the marks, thresholds and statuses a student was actually graded
--    against are frozen into `assessment_results.grading_snapshot_json`, so editing or
--    deleting a row here can never rewrite a finalized result.
--
-- 2. `assessment_results.grading_snapshot_json` / `snapshot_version` — that frozen
--    snapshot (overall totals, overall status, per-category marks/thresholds/statuses and
--    a fingerprint of the configuration in force). `snapshot_version` is the FORMAT
--    version of the stored JSON, not a configuration version. Existing rows keep NULL:
--    they are read with the live derivation exactly as before, never backfilled with a
--    guess.
--
-- Idempotent: safe to re-run. Mirrored by guards in SchemaMigrationConfig because
-- ddl-auto=validate runs BEFORE the guard chain, so a reset DB needs this applied (or the
-- guard to have run) before the backend starts.

CREATE TABLE IF NOT EXISTS assessment_category_criteria (
    criteria_id BIGINT NOT NULL AUTO_INCREMENT,
    assessment_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    passing_percentage DOUBLE NOT NULL,
    required BIT(1) NOT NULL DEFAULT b'1',
    created_at DATETIME(6) NULL,
    updated_at DATETIME(6) NULL,
    PRIMARY KEY (criteria_id),
    UNIQUE KEY uq_category_criteria_assessment_category (assessment_id, category_id),
    KEY idx_category_criteria_category (category_id),
    CONSTRAINT fk_category_criteria_assessment FOREIGN KEY (assessment_id)
        REFERENCES assessments (assessment_id) ON DELETE CASCADE,
    CONSTRAINT fk_category_criteria_category FOREIGN KEY (category_id)
        REFERENCES assessment_categories (category_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Frozen grading snapshot. LONGTEXT (not JSON) so the column works on MySQL 5.7 as well as
-- 8.x; the application owns the shape and validates the format version on read.
-- Guarded so a re-run does not fail on an already-migrated database.
SET @has_snapshot_json = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_results'
      AND COLUMN_NAME = 'grading_snapshot_json');
SET @sql = IF(@has_snapshot_json = 0,
    'ALTER TABLE assessment_results ADD COLUMN grading_snapshot_json LONGTEXT NULL',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_snapshot_version = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_results'
      AND COLUMN_NAME = 'snapshot_version');
SET @sql = IF(@has_snapshot_version = 0,
    'ALTER TABLE assessment_results ADD COLUMN snapshot_version INT NULL',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
