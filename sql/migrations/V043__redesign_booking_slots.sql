-- V043: Redesign booking_slots table for venue-allocation-based booking.
-- Drops the old AdminBookingSlot table and recreates it with references
-- to venue_allocations and allocation_schedules.

-- Preserve historical data by renaming old table.
SET @old_exists = (SELECT COUNT(*) FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking_slots');
SET @sql = IF(@old_exists > 0,
    'RENAME TABLE booking_slots TO booking_slots_legacy',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- New booking_slots: generated bookable time windows from allocation schedules.
CREATE TABLE IF NOT EXISTS booking_slots (
    slot_id BIGINT NOT NULL AUTO_INCREMENT,
    allocation_id BIGINT NOT NULL,
    schedule_id BIGINT NOT NULL,
    start_datetime DATETIME NOT NULL,
    end_datetime DATETIME NOT NULL,
    duration_minutes INT NOT NULL,
    capacity INT NOT NULL,
    booked_count INT NOT NULL DEFAULT 0,
    opens_at DATETIME NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NULL,
    PRIMARY KEY (slot_id),
    CONSTRAINT fk_bs_allocation FOREIGN KEY (allocation_id) REFERENCES venue_allocations(allocation_id),
    CONSTRAINT fk_bs_schedule FOREIGN KEY (schedule_id) REFERENCES allocation_schedules(schedule_id),
    INDEX idx_bs_allocation (allocation_id),
    INDEX idx_bs_status_opens (status, opens_at),
    INDEX idx_bs_start (start_datetime),
    INDEX idx_bs_end (end_datetime)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
