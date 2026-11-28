-- V099: Blueprint marks target & multi-form/option-seed tracking on attempts (additive, idempotent).

SET @col_tm := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_blueprint_rows' AND COLUMN_NAME = 'target_marks'
);
SET @sql_tm := IF(@col_tm = 0, 'ALTER TABLE assessment_blueprint_rows ADD COLUMN target_marks DOUBLE NULL', 'SELECT 1');
PREPARE s1 FROM @sql_tm; EXECUTE s1; DEALLOCATE PREPARE s1;

SET @col_fc := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_attempts' AND COLUMN_NAME = 'form_code'
);
SET @sql_fc := IF(@col_fc = 0, 'ALTER TABLE assessment_attempts ADD COLUMN form_code VARCHAR(20) NULL', 'SELECT 1');
PREPARE s2 FROM @sql_fc; EXECUTE s2; DEALLOCATE PREPARE s2;

SET @col_os := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_attempts' AND COLUMN_NAME = 'option_seed'
);
SET @sql_os := IF(@col_os = 0, 'ALTER TABLE assessment_attempts ADD COLUMN option_seed BIGINT NULL', 'SELECT 1');
PREPARE s3 FROM @sql_os; EXECUTE s3; DEALLOCATE PREPARE s3;

