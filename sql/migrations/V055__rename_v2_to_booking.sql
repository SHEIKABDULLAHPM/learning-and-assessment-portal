-- ============================================================================
-- V055: Remove "V2" terminology from the booking schema (Booking System V1 is gone).
-- ----------------------------------------------------------------------------
-- After Booking V1 was removed (V053) and V1 allocation data dropped (V054),
-- only Booking System V2 remains. This migration renames the V2-named schema
-- objects to their standardized Booking System / Booking Slot names:
--
--   TABLE  booking_slots_v2  ->  booking_slots
--   COLUMN student_bookings.slot_v2_id -> slot_id
--
-- Safety (verified before writing):
--   * No `booking_slots` table exists (V053 dropped the V1 one)  -> no rename collision.
--   * No `student_bookings.slot_id` column exists (V053 dropped it) -> no collision.
--   * Renaming a column keeps MySQL's FK pointing at the renamed column, so the
--     FK constraint (FK2dma340j6pg212wuer3vxhvuw -> booking_slots.slot_id) stays
--     functionally intact. No structure/relationship change.
--
-- This is a pure RENAME (no data loss, no data change). Idempotent: guarded so
-- re-running does nothing if the target names already exist.
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Rename table booking_slots_v2 -> booking_slots (only if source exists and
--    destination does not).
-- ----------------------------------------------------------------------------
USE learning_and_assessment_portal;

SET @src_table = NULL;
SET @src_table = (
    SELECT TABLE_NAME FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking_slots_v2'
    LIMIT 1
);

SET @dst_present = NULL;
SET @dst_present = (
    SELECT TABLE_NAME FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking_slots'
    LIMIT 1
);

SET @sql = IF(
    @src_table IS NOT NULL AND @dst_present IS NULL,
    'RENAME TABLE booking_slots_v2 TO booking_slots',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ----------------------------------------------------------------------------
-- 2. Rename column student_bookings.slot_v2_id -> slot_id (only if source col
--    exists and destination col does not). The FK follows the renamed column.
-- ----------------------------------------------------------------------------
SET @src_col = NULL;
SET @src_col = (
    SELECT COLUMN_NAME FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student_bookings' AND COLUMN_NAME = 'slot_v2_id'
    LIMIT 1
);

SET @dst_col = NULL;
SET @dst_col = (
    SELECT COLUMN_NAME FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student_bookings' AND COLUMN_NAME = 'slot_id'
    LIMIT 1
);

SET @sql = IF(
    @src_col IS NOT NULL AND @dst_col IS NULL,
    'ALTER TABLE student_bookings RENAME COLUMN slot_v2_id TO slot_id',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ============================================================================
-- Expected post-condition:
--   booking_slots  exists (was booking_slots_v2, 8 rows)
--   booking_slots_v2  gone
--   student_bookings.slot_id exists (11 rows), slot_v2_id gone
--   FKs intact; all 11 student_bookings still reference slots 6-13
-- ============================================================================