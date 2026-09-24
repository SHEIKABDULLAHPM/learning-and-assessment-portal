-- V065: Add the ADMIN-CONFIGURABLE retention period for auto-cleanup of
-- EXPIRED booking slots and their student bookings.
--
-- Background: the booking system already auto-expires slots (ACTIVE -> EXPIRED
-- once end_datetime passes) and auto-expires each slot's stale student bookings
-- (BOOKED/CONFIRMED -> EXPIRED). It does NOT remove the (now useless) EXPIRED
-- slot row itself or its children (booking_slot_allocations /
-- booking_slot_eligibilities / student_bookings), so the live DB accumulates
-- expired slot rows forever, and an admin cannot delete an EXPIRED slot that
-- still has student-bookings rows (all three children reference booking_slots
-- with NO ACTION delete rules -> FK constraint on any direct slot delete). The
-- only manual workaround today is to cancel/expire every booking individually,
-- which contradicts the desired automated lifecycle.
--
-- This migration adds system_settings.booking_slot_cleanup_hours (default 24):
-- the number of hours after a slot's end_datetime before it is automatically
-- removed along with its bookings (delete order: student_bookings ->
-- booking_slot_allocations -> booking_slot_eligibilities -> booking_slots).
-- The value is Admin-editable via GET/PUT /api/admin/settings and the
-- System Settings page; the hourly cleanup sweep in BookingEngine reads it.
-- 0 or negative disables auto-cleanup.
--
-- Idempotent: only adds the column when missing (safe on fresh installs).

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'system_settings' AND COLUMN_NAME = 'booking_slot_cleanup_hours');

SET @sql = IF(@col = 0,
    'ALTER TABLE system_settings ADD COLUMN booking_slot_cleanup_hours INT NOT NULL DEFAULT 24',
    'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;