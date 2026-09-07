-- V052: Track the exact venue allocation assigned to a student booking.
--
-- Capacity is enforced per allocation (a "lane" within a physical venue). The
-- booking previously only stored the denormalized venue name (allocated_venue_name),
-- which cannot distinguish allocations that share the same physical venue. Recording
-- the allocation id lets the booking engine enforce per-allocation capacity exactly
-- and count both V1 and V2 bookings assigned to the same lane.

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student_bookings' AND COLUMN_NAME = 'allocated_allocation_id');

SET @sql = IF(@col = 0,
    'ALTER TABLE student_bookings ADD COLUMN allocated_allocation_id BIGINT NULL AFTER allocated_venue_name',
    'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- Index for the per-allocation capacity overlap query.
SET @idx = (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student_bookings' AND INDEX_NAME = 'idx_sb_alloc');

SET @sql2 = IF(@idx = 0,
    'CREATE INDEX idx_sb_alloc ON student_bookings(allocated_allocation_id, status)',
    'SELECT 1');
PREPARE stmt2 FROM @sql2; EXECUTE stmt2; DEALLOCATE PREPARE stmt2;

-- FK (nullable, cascade-safe on allocation delete).
SET @fk = (SELECT COUNT(*) FROM information_schema.KEY_COLUMN_USAGE
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student_bookings'
      AND COLUMN_NAME = 'allocated_allocation_id' AND CONSTRAINT_NAME = 'fk_sb_alloc');

SET @sql3 = IF(@fk = 0,
    'ALTER TABLE student_bookings ADD CONSTRAINT fk_sb_alloc FOREIGN KEY (allocated_allocation_id) REFERENCES venue_allocations(allocation_id) ON DELETE SET NULL',
    'SELECT 1');
PREPARE stmt3 FROM @sql3; EXECUTE stmt3; DEALLOCATE PREPARE stmt3;