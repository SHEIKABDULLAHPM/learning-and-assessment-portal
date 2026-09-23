-- V061: Drop the obsolete result-visibility toggles.
--
-- show_proctoring_info / show_detailed_result ("Show proctoring details" /
-- "Show detailed results & source") were instructor Result Settings toggles.
-- They are not part of the redesigned result flow: the Manual Correction
-- verdict flow REQUIRES the instructor report to always carry the student's
-- source code and proctoring details (hiding them would make verdicts
-- un-judgeable), and after a result is published the student always sees the
-- full detail. The settings were removed from the UI, DTOs, entity, and
-- service gating; these columns are dropped so no stale optional branch can
-- resurface.
--
-- Safe on fresh installs (idempotent guards resolve by column existence).

-- Drop show_proctoring_info if it still exists.
SET @col1 = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessments' AND COLUMN_NAME = 'show_proctoring_info');

SET @sql1 = IF(@col1 > 0,
    'ALTER TABLE assessments DROP COLUMN show_proctoring_info',
    'SELECT 1');
PREPARE stmt1 FROM @sql1; EXECUTE stmt1; DEALLOCATE PREPARE stmt1;

-- Drop show_detailed_result if it still exists.
SET @col2 = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessments' AND COLUMN_NAME = 'show_detailed_result');

SET @sql2 = IF(@col2 > 0,
    'ALTER TABLE assessments DROP COLUMN show_detailed_result',
    'SELECT 1');
PREPARE stmt2 FROM @sql2; EXECUTE stmt2; DEALLOCATE PREPARE stmt2;