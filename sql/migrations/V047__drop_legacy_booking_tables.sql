-- V047: Drop legacy booking system tables.
-- The new venue-allocation-based booking system (booking_slots + student_bookings)
-- is now the sole authoritative booking flow. assessment_slots and
-- booking_slots_legacy are no longer needed.

-- Drop assessment_attempts.slot_id FK and column (legacy reference).
-- New bookings use booking_id instead.
SET @fk_exists = (SELECT COUNT(*) FROM information_schema.TABLE_CONSTRAINTS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_attempts'
    AND CONSTRAINT_NAME = 'fk_attempt_slot');
SET @sql = IF(@fk_exists > 0,
    'ALTER TABLE assessment_attempts DROP FOREIGN KEY fk_attempt_slot',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_attempts'
    AND COLUMN_NAME = 'slot_id');
SET @sql = IF(@col_exists > 0,
    'ALTER TABLE assessment_attempts DROP COLUMN slot_id',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Drop legacy assessment_slots table.
SET @table_exists = (SELECT COUNT(*) FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_slots');
SET @sql = IF(@table_exists > 0,
    'DROP TABLE assessment_slots',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Drop legacy booking_slots_legacy table (renamed from V040 original booking_slots).
SET @legacy_exists = (SELECT COUNT(*) FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking_slots_legacy');
SET @sql = IF(@legacy_exists > 0,
    'DROP TABLE booking_slots_legacy',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
