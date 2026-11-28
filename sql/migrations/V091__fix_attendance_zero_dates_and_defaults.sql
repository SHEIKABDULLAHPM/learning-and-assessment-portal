-- V091: Ensure clean datetime defaults and convert any residual zero dates in assessment_attendance
UPDATE assessment_attendance
SET created_at = NOW(6)
WHERE CAST(created_at AS CHAR) LIKE '0000-00-00%' OR created_at IS NULL;

UPDATE assessment_attendance
SET updated_at = NOW(6)
WHERE CAST(updated_at AS CHAR) LIKE '0000-00-00%' OR updated_at IS NULL;

ALTER TABLE assessment_attendance
  MODIFY COLUMN created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  MODIFY COLUMN updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6);

