-- V063: Add an index on student_bookings.allocated_allocation_id so the
-- lane-capacity gate is confined to one allocation's key range.
--
-- The booking lane gate `countAllocationOverlappingBookingsForUpdate` runs
-- `SELECT COUNT(...) FROM student_bookings ... FOR UPDATE` per candidate venue
-- allocation. With NO index on `allocated_allocation_id` (and none leading with
-- it), InnoDB plans the FOR UPDATE count as a scan of the PRIMARY index across
-- the WHOLE table, taking next-key locks on every scanned row. Two lanes on
-- DIFFERENT allocations whose slot windows are adjacent/overlapping (e.g. a
-- 30-min lane 09:30-10:00 on allocation 7 and a 30-min lane 10:00-10:30 on
-- allocation 8) then deadlock (SQL 1213) because their full-table scans
-- interleave on the same primary-key pages. The per-allocation pessimistic
-- lock in `BookingEngine.bookSlot` serializes ONLY same-allocation lanes, so it
-- cannot prevent cross-allocation full-scan collisions.
--
-- This index makes each lane's scan (WHERE allocated_allocation_id = ? AND
-- slot_id IN (...)) traverse just that allocation's b-tree range; next-key
-- locks then stay within the allocation's own key range, so lanes on different
-- allocations never contend (and same-allocation lanes are already serialized
-- by the venue_allocation row lock).

CREATE INDEX idx_student_bookings_alloc_slot
    ON student_bookings (allocated_allocation_id, slot_id);