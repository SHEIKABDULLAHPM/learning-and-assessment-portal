-- V046: Remove old slot scheduling columns from assessments.
-- These are now managed by venue allocations and allocation_schedules.
-- The assessment's own durationMinutes is retained as the exam duration requirement.

-- Remove old slot scheduling columns (drop FK constraints first if they exist).
-- We use procedural safety to avoid errors if constraints don't exist.

SET @old_start_date = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessments' AND COLUMN_NAME = 'slot_start_date');
SET @sql = IF(@old_start_date > 0,
    'ALTER TABLE assessments DROP COLUMN slot_start_date',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_end_date = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessments' AND COLUMN_NAME = 'slot_end_date');
SET @sql = IF(@old_end_date > 0,
    'ALTER TABLE assessments DROP COLUMN slot_end_date',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_start_hour = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessments' AND COLUMN_NAME = 'slot_start_hour');
SET @sql = IF(@old_start_hour > 0,
    'ALTER TABLE assessments DROP COLUMN slot_start_hour',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_end_hour = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessments' AND COLUMN_NAME = 'slot_end_hour');
SET @sql = IF(@old_end_hour > 0,
    'ALTER TABLE assessments DROP COLUMN slot_end_hour',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_total = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessments' AND COLUMN_NAME = 'total_slots');
SET @sql = IF(@old_total > 0,
    'ALTER TABLE assessments DROP COLUMN total_slots',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_cap = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessments' AND COLUMN_NAME = 'capacity_per_slot');
SET @sql = IF(@old_cap > 0,
    'ALTER TABLE assessments DROP COLUMN capacity_per_slot',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @old_booked = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessments' AND COLUMN_NAME = 'booked_slots');
SET @sql = IF(@old_booked > 0,
    'ALTER TABLE assessments DROP COLUMN booked_slots',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
