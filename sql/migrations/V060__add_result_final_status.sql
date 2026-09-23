-- V060: Result correction-workflow final status.
-- Adds the final_status column used by the Manual Correction (MANUAL result
-- visibility) / Automatic Correction (IMMEDIATE) workflows.
--
-- NOTE: NO SchemaMigrationConfig guard — apply manually (same convention as V059):
--   docker exec lap-mysql env MYSQL_PWD=rootpass123 mysql -uroot learning_and_assessment_portal < sql/migrations/V060__add_result_final_status.sql
-- Must be applied BEFORE restarting the backend (ddl-auto=validate).

ALTER TABLE assessment_results
    ADD COLUMN final_status ENUM('PENDING','CLEARED','NOT_CLEARED','BLOCKED') NOT NULL DEFAULT 'PENDING' AFTER published,
    ADD COLUMN verdict_reason VARCHAR(1000) NULL AFTER final_status;

-- Ensure the level-progression history source enum accepts instructor verdicts.
-- (Idempotent under a plain VARCHAR/ENUM that already contains INSTRUCTOR.)
ALTER TABLE student_level_status_history
    MODIFY COLUMN change_source ENUM('ASSESSMENT','PROCTORING','ADMIN','INSTRUCTOR','SYSTEM') NOT NULL;

-- Backfill: results created before the manual-correction model were auto-graded
-- (IMMEDIATE). CLEARED when the score meets the pass marks, otherwise NOT_CLEARED.
UPDATE assessment_results ar
JOIN assessments a ON a.assessment_id = ar.assessment_id
SET ar.final_status = CASE
    WHEN ar.percentage >= COALESCE(a.pass_marks, 100) THEN 'CLEARED'
    ELSE 'NOT_CLEARED'
END
WHERE ar.final_status = 'PENDING';