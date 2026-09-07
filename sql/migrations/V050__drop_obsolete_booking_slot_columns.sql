-- V050: Remove obsolete V040-era columns from booking_slots.
-- The venue-allocation redesign (V043) replaced the COMMON/COURSE scope model with
-- allocation/schedule-based booking. The old course_id/scope columns are no longer
-- mapped by the BookingSlot entity or referenced anywhere in code; they only exist
-- on DBs that were ALTERed in place during development (a V043-style table carries
-- both old and new columns). Dropping them removes the stale aggregate without
-- affecting current booking semantics (slots are keyed by allocation + schedule).
-- Idempotent: each statement only runs when its target column/index/FK exists.

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking_slots' AND COLUMN_NAME = 'course_id');

SET @fk = (SELECT COUNT(*) FROM information_schema.KEY_COLUMN_USAGE
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking_slots'
      AND COLUMN_NAME = 'course_id' AND CONSTRAINT_NAME = 'fk_bs_course');
SET @sql = IF(@fk > 0, 'ALTER TABLE booking_slots DROP FOREIGN KEY fk_bs_course', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx = (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking_slots' AND INDEX_NAME = 'idx_bs_course');
SET @sql = IF(@idx > 0, 'ALTER TABLE booking_slots DROP INDEX idx_bs_course', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF(@col > 0, 'ALTER TABLE booking_slots DROP COLUMN course_id', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @scope = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking_slots' AND COLUMN_NAME = 'scope');
SET @sql = IF(@scope > 0, 'ALTER TABLE booking_slots DROP COLUMN scope', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;