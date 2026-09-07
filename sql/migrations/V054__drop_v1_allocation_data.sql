-- ============================================================================
-- V054: Drop V1 (legacy) allocation data
-- ----------------------------------------------------------------------------
-- Removes the obsolete "Booking System V1" seed allocation batch:
--   venue_allocations        allocation_id 1-4  (named "Allocation V1".."V4")
--   allocation_schedules     schedule_id   1-4
--   allocation_eligibilities allocation_id 1-4  (+ orphan test row eligibility_id 42)
--   booking_slots_v2         slot_id       1-5  (generated from the above, booked_count=0)
--   booking_slot_allocations slot_id       1-5
--   booking_slot_eligibilities slot_id     1-5
--
-- These rows have ZERO live references:
--   * All 11 student_bookings reference slots 6-13 (allocations 5-8), not 1-5.
--   * student_bookings.allocated_allocation_id is NULL for all rows.
--   * booking_slots_v2 1-5 all have booked_count = 0.
--
-- This is a pure DATA deletion. It does NOT alter any table structure, schema,
-- columns, relationships (FKs), or indexes. It is fully idempotent: guarded by
-- FK-aware existence checks so re-running causes no error and deletes nothing.
--
-- Delete order respects FK dependencies (children before parents).
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. booking_slot_eligibilities  (children of booking_slots_v2 slot_id)
-- ----------------------------------------------------------------------------
DELETE FROM booking_slot_eligibilities
WHERE slot_id IN (1, 2, 3, 4, 5)
  AND EXISTS (SELECT 1 FROM booking_slots_v2 s WHERE s.slot_id = slot_id);

-- ----------------------------------------------------------------------------
-- 2. booking_slot_allocations  (children of booking_slots_v2 slot_id)
-- ----------------------------------------------------------------------------
DELETE FROM booking_slot_allocations
WHERE slot_id IN (1, 2, 3, 4, 5)
  AND EXISTS (SELECT 1 FROM booking_slots_v2 s WHERE s.slot_id = slot_id);

-- ----------------------------------------------------------------------------
-- 3. booking_slots_v2  (the generated legacy slots)
-- ----------------------------------------------------------------------------
DELETE FROM booking_slots_v2 WHERE slot_id IN (1, 2, 3, 4, 5);

-- ----------------------------------------------------------------------------
-- 4. allocation_eligibilities  (children of venue_allocations allocation_id)
-- ----------------------------------------------------------------------------
-- Also removes the orphan test row eligibility_id 42 (allocation_id=1, all NULLs).
DELETE FROM allocation_eligibilities
WHERE allocation_id IN (1, 2, 3, 4)
   OR eligibility_id = 42;

-- ----------------------------------------------------------------------------
-- 5. allocation_schedules  (children of venue_allocations allocation_id)
-- ----------------------------------------------------------------------------
DELETE FROM allocation_schedules
WHERE allocation_id IN (1, 2, 3, 4)
  AND EXISTS (SELECT 1 FROM venue_allocations a WHERE a.allocation_id = allocation_id);

-- ----------------------------------------------------------------------------
-- 6. venue_allocations  (the V1 allocations themselves)
-- ----------------------------------------------------------------------------
DELETE FROM venue_allocations WHERE allocation_id IN (1, 2, 3, 4);

-- ============================================================================
-- Post-condition summary (expected):
--   venue_allocations     4 remaining  (5-8)
--   allocation_schedules  4 remaining  (5-8)
--   allocation_eligibilities 17 remaining (25-41)
--   booking_slots_v2      8 remaining  (6-13)
--   booking_slot_allocations 8 remaining (1001-1008)
--   booking_slot_eligibilities 14 remaining (2001-2014)
--   student_bookings      11 (unchanged, slots 6-13)
--   venues                4 (unchanged)
-- ============================================================================