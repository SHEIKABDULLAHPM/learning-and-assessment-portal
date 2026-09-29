-- V066: Booking Availability (opens_at) + Booking Closes At (closes_at) on
-- booking_slots, plus the availability-query index.
--
-- Booking Availability must be strictly separate from:
--   * Slot Date        -> booking_slots.start_datetime / end_datetime
--   * Venue time       -> allocation_schedules.daily_start_time / daily_end_time
--   * Assessment timing-> assessments.duration_minutes
-- opens_at is when STUDENTS may start booking the window; closes_at (nullable)
-- is the booking-window expiry (null = open until the slot ends).
--
-- This file mirrors the SchemaMigrationConfig V066 guard and is idempotent
-- (safe to run on a DB where the guard already applied, and safe where the
-- column was added NULL by an earlier partial run).

-- 1) opens_at column (added nullable first so a fresh/partial DB cannot fail)
SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking_slots' AND COLUMN_NAME = 'opens_at');
SET @sql = IF(@col = 0,
    'ALTER TABLE booking_slots ADD COLUMN opens_at DATETIME NULL',
    'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2) closes_at column (nullable by design)
SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking_slots' AND COLUMN_NAME = 'closes_at');
SET @sql = IF(@col = 0,
    'ALTER TABLE booking_slots ADD COLUMN closes_at DATETIME NULL',
    'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 3) Backfill legacy null opens_at from the slot's own start (open at start).
--    Never rewrites an existing opens_at.
UPDATE booking_slots SET opens_at = start_datetime WHERE opens_at IS NULL;

-- 4) Tighten to NOT NULL (matches the entity's nullable = false).
SET @nn = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking_slots'
      AND COLUMN_NAME = 'opens_at' AND IS_NULLABLE = 'NO');
SET @sql = IF(@nn = 0,
    'ALTER TABLE booking_slots MODIFY COLUMN opens_at DATETIME NOT NULL',
    'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 5) Availability queries filter (status, opens_at) against :now on every
--    student slot listing.
SET @idx = (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking_slots'
      AND INDEX_NAME = 'idx_bs_status_opens');
SET @sql = IF(@idx = 0,
    'CREATE INDEX idx_bs_status_opens ON booking_slots (status, opens_at)',
    'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
