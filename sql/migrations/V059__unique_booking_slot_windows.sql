-- ============================================================================
-- V059: Unique (start_datetime, end_datetime, duration_minutes) on booking_slots.
-- ----------------------------------------------------------------------------
-- BookingSlot is the primary booking entity: EXACTLY ONE row per unique time
-- window (start + duration). The generator, BookingSlotController.createSlot,
-- and the bulk-generate flow all deduplicate on this triple — this migration
-- makes that invariant an actual DB constraint so a code regression can never
-- create a second BookingSlot for the same window (which would double-count
-- capacity and duplicate mappings).
--
-- Safety (verified before writing):
--   * booking_slots is empty at apply time (V054/V057 purged the data), so the
--     index has no rows to dedupe — apply is trivially safe, no data change.
--   * No existing index covers all three columns (idx_* are single-column), so
--     no index collision.
--
-- This is a pure ADD CONSTRAINT (no data loss/change). Idempotent: guarded so
-- re-running does nothing if the index already exists.
-- ============================================================================

USE learning_and_assessment_portal;

SET @idx_exists = NULL;
SET @idx_exists = (
    SELECT index_name FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking_slots' AND index_name = 'uq_booking_slot_window'
    LIMIT 1
);

SET @sql = IF(
    @idx_exists IS NULL,
    'ALTER TABLE booking_slots ADD UNIQUE INDEX uq_booking_slot_window (start_datetime, end_datetime, duration_minutes)',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ============================================================================
-- Expected post-condition:
--   booking_slots has unique index uq_booking_slot_window
-- ============================================================================