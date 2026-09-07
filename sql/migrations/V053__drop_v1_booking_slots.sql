-- V053: Remove the legacy Booking System V1 entirely.
--
-- V1 was the booking_slots/BookingSlot system. It was superseded by the V2
-- architecture (booking_slots_v2/BookingSlotV2/student_bookings.slot_v2_id) which
-- is what the student UI, booking engine, proctoring, and level display consume.
-- This migration drops the V1 table and the V1 slot FK/column on student_bookings.
--
-- The only FK referencing booking_slots was student_bookings.slot_id
-- (constraint name FK8c7hndgy1adb8eqdn2p5wisin in this DB; we resolve it by
-- column rather than hard-coding the generated name for portability). All
-- student_bookings rows already carry both slot_id and slot_v2_id, so dropping
-- slot_id loses no window data.
--
-- Run manually if the DB's hibernate ddl-auto=validate resolves before the
-- schema guard runs. Safe on fresh installs (idempotent guards).

-- 1. Drop the student_bookings.slot_id FK (resolve the constraint by column).
SET @fk = (SELECT CONSTRAINT_NAME FROM information_schema.KEY_COLUMN_USAGE
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student_bookings'
      AND COLUMN_NAME = 'slot_id' AND REFERENCED_TABLE_NAME = 'booking_slots'
    LIMIT 1);

SET @sql1 = IF(@fk IS NOT NULL,
    CONCAT('ALTER TABLE student_bookings DROP FOREIGN KEY `', @fk, '`'),
    'SELECT 1');
PREPARE stmt1 FROM @sql1; EXECUTE stmt1; DEALLOCATE PREPARE stmt1;

-- Drop any index that still references slot_id on student_bookings (MySQL removes
-- single-column indexes automatically when the column drops, but an explicit drop
-- is harmless and keeps the drop of the column itself from failing on a leftover).
SET @idx = (SELECT INDEX_NAME FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student_bookings'
      AND COLUMN_NAME = 'slot_id'
    GROUP BY INDEX_NAME HAVING COUNT(*) = 1
    LIMIT 1);

SET @sql2 = IF(@idx IS NOT NULL,
    CONCAT('ALTER TABLE student_bookings DROP INDEX `', @idx, '`'),
    'SELECT 1');
PREPARE stmt2 FROM @sql2; EXECUTE stmt2; DEALLOCATE PREPARE stmt2;

-- 2. Drop the student_bookings.slot_id column (V1 slot reference).
SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student_bookings' AND COLUMN_NAME = 'slot_id');

SET @sql3 = IF(@col > 0,
    'ALTER TABLE student_bookings DROP COLUMN slot_id',
    'SELECT 1');
PREPARE stmt3 FROM @sql3; EXECUTE stmt3; DEALLOCATE PREPARE stmt3;

-- 3. Drop the legacy V1 booking_slots table.
SET @tbl = (SELECT COUNT(*) FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking_slots');

SET @sql4 = IF(@tbl > 0,
    'DROP TABLE booking_slots',
    'SELECT 1');
PREPARE stmt4 FROM @sql4; EXECUTE stmt4; DEALLOCATE PREPARE stmt4;