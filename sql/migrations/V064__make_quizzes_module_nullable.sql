-- V064: Make Quizzes.module_id nullable.
--
-- Quizzes are being migrated from Module-linked to Level-linked (Overall Level
-- Quiz). A level quiz is attached via quizzes.level_id and has NO module
-- (module_id = NULL). The column must accept NULL so a quiz can be owned by a
-- level alone; existing module quizzes keep their module_id untouched.
--
-- Safe on fresh installs (idempotent guard resolves by nullability) and does
-- not touch existing rows or the module FK/index.

-- Only widen when module_id is currently NOT NULL.
SET @is_null = (SELECT IS_NULLABLE FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'quizzes' AND COLUMN_NAME = 'module_id');

SET @sql = IF(COALESCE(@is_null, 'NO') <> 'YES',
    'ALTER TABLE quizzes MODIFY COLUMN module_id INT NULL',
    'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;