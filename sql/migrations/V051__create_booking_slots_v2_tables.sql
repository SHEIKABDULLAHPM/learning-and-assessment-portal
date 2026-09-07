-- V051: Create BookingSlotV2-based tables for the slot-based booking architecture.
--
-- Architecture change:
--   OLD: BookingSlot tied to VenueAllocation (duplicate slots per venue)
--   NEW: BookingSlotV2 is a student-facing time window (one per unique window)
--        VenueAllocation is used internally for venue allocation at booking time
--
-- New tables:
--   booking_slots_v2         - Student-facing time windows
--   booking_slot_eligibilities - Course/level/assessment mapping for slots
--   booking_slot_allocations  - Maps slots to eligible venue allocations (internal)
--
-- Modified tables:
--   student_bookings - Added slot_v2_id, allocated_venue_name columns

-- ─── booking_slots_v2 ─────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS booking_slots_v2 (
    slot_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    start_datetime DATETIME NOT NULL,
    end_datetime DATETIME NOT NULL,
    duration_minutes INT NOT NULL,
    max_capacity INT NOT NULL DEFAULT 0,
    booked_count INT NOT NULL DEFAULT 0,
    opens_at DATETIME NOT NULL,
    closes_at DATETIME NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NULL,
    INDEX idx_bsv2_status (status),
    INDEX idx_bsv2_start (start_datetime),
    INDEX idx_bsv2_end (end_datetime),
    INDEX idx_bsv2_status_start (status, start_datetime),
    UNIQUE INDEX idx_bsv2_window_unique (start_datetime, end_datetime, duration_minutes)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ─── booking_slot_eligibilities ───────────────────────────────────
CREATE TABLE IF NOT EXISTS booking_slot_eligibilities (
    eligibility_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    slot_id BIGINT NOT NULL,
    course_id INT NULL,
    level_id BIGINT NULL,
    assessment_id BIGINT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_bse_slot (slot_id),
    INDEX idx_bse_course (course_id),
    INDEX idx_bse_level (level_id),
    INDEX idx_bse_assessment (assessment_id),
    INDEX idx_bse_slot_assessment (slot_id, assessment_id),
    INDEX idx_bse_slot_course_level (slot_id, course_id, level_id),
    CONSTRAINT fk_bse_slot FOREIGN KEY (slot_id) REFERENCES booking_slots_v2(slot_id) ON DELETE CASCADE,
    CONSTRAINT fk_bse_course FOREIGN KEY (course_id) REFERENCES courses(course_id) ON DELETE SET NULL,
    CONSTRAINT fk_bse_level FOREIGN KEY (level_id) REFERENCES course_levels(level_id) ON DELETE SET NULL,
    CONSTRAINT fk_bse_assessment FOREIGN KEY (assessment_id) REFERENCES assessments(assessment_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ─── booking_slot_allocations ─────────────────────────────────────
CREATE TABLE IF NOT EXISTS booking_slot_allocations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    slot_id BIGINT NOT NULL,
    allocation_id BIGINT NOT NULL,
    allocation_capacity INT NOT NULL DEFAULT 0,
    priority INT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_bsa_slot (slot_id),
    INDEX idx_bsa_allocation (allocation_id),
    UNIQUE INDEX idx_bsa_slot_allocation (slot_id, allocation_id),
    CONSTRAINT fk_bsa_slot FOREIGN KEY (slot_id) REFERENCES booking_slots_v2(slot_id) ON DELETE CASCADE,
    CONSTRAINT fk_bsa_allocation FOREIGN KEY (allocation_id) REFERENCES venue_allocations(allocation_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ─── student_bookings: add V2 columns ─────────────────────────────
-- slot_v2_id: FK to booking_slots_v2 for V2 bookings (nullable for backward compat)
-- allocated_venue_name: denormalized venue name for quick access

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student_bookings' AND COLUMN_NAME = 'slot_v2_id');

SET @sql = IF(@col = 0,
    'ALTER TABLE student_bookings ADD COLUMN slot_v2_id BIGINT NULL AFTER slot_id',
    'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col2 = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student_bookings' AND COLUMN_NAME = 'allocated_venue_name');

SET @sql2 = IF(@col2 = 0,
    'ALTER TABLE student_bookings ADD COLUMN allocated_venue_name VARCHAR(100) NULL',
    'SELECT 1');
PREPARE stmt2 FROM @sql2; EXECUTE stmt2; DEALLOCATE PREPARE stmt2;

-- Make slot_id nullable for V2 bookings that don't reference legacy slots
SET @nullable = (SELECT IS_NULLABLE FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student_bookings' AND COLUMN_NAME = 'slot_id');

SET @sql3 = IF(@nullable = 'NO',
    'ALTER TABLE student_bookings MODIFY COLUMN slot_id BIGINT NULL',
    'SELECT 1');
PREPARE stmt3 FROM @sql3; EXECUTE stmt3; DEALLOCATE PREPARE stmt3;

-- Add FK for slot_v2_id if it doesn't exist
SET @fk_exists = (SELECT COUNT(*) FROM information_schema.KEY_COLUMN_USAGE
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student_bookings'
      AND COLUMN_NAME = 'slot_v2_id' AND CONSTRAINT_NAME = 'fk_sb_slot_v2');

SET @sql4 = IF(@fk_exists = 0,
    'ALTER TABLE student_bookings ADD CONSTRAINT fk_sb_slot_v2 FOREIGN KEY (slot_v2_id) REFERENCES booking_slots_v2(slot_id) ON DELETE SET NULL',
    'SELECT 1');
PREPARE stmt4 FROM @sql4; EXECUTE stmt4; DEALLOCATE PREPARE stmt4;

-- Add index on slot_v2_id for efficient queries
SET @idx_exists = (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student_bookings' AND INDEX_NAME = 'idx_sb_slot_v2');

SET @sql5 = IF(@idx_exists = 0,
    'CREATE INDEX idx_sb_slot_v2 ON student_bookings(slot_v2_id)',
    'SELECT 1');
PREPARE stmt5 FROM @sql5; EXECUTE stmt5; DEALLOCATE PREPARE stmt5;
