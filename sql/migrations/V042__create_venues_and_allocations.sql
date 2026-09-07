-- V042: Venue-capacity and priority-based booking system.
-- Creates venues, venue_allocations, allocation_eligibilities, and allocation_schedules
-- tables that replace the old flat booking_slots model.

-- Physical venues with configurable capacity and priority.
CREATE TABLE IF NOT EXISTS venues (
    venue_id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    physical_capacity INT NOT NULL,
    priority INT NOT NULL DEFAULT 0,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NULL,
    PRIMARY KEY (venue_id),
    INDEX idx_venues_priority (priority),
    INDEX idx_venues_enabled (enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Allocation capacity pools within venues.
-- A single venue can have multiple independent allocations,
-- each with its own capacity, priority, and eligibility rules.
CREATE TABLE IF NOT EXISTS venue_allocations (
    allocation_id BIGINT NOT NULL AUTO_INCREMENT,
    venue_id BIGINT NOT NULL,
    name VARCHAR(150) NOT NULL,
    capacity INT NOT NULL,
    priority INT NOT NULL DEFAULT 0,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NULL,
    PRIMARY KEY (allocation_id),
    CONSTRAINT fk_va_venue FOREIGN KEY (venue_id) REFERENCES venues(venue_id) ON DELETE CASCADE,
    INDEX idx_va_venue (venue_id),
    INDEX idx_va_priority (priority)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Eligibility mappings: which courses, levels, and assessments each allocation supports.
-- All three columns are nullable — NULL means "all" for that dimension.
CREATE TABLE IF NOT EXISTS allocation_eligibilities (
    eligibility_id BIGINT NOT NULL AUTO_INCREMENT,
    allocation_id BIGINT NOT NULL,
    course_id INT NULL,
    level_id BIGINT NULL,
    assessment_id BIGINT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (eligibility_id),
    CONSTRAINT fk_ae_allocation FOREIGN KEY (allocation_id) REFERENCES venue_allocations(allocation_id) ON DELETE CASCADE,
    INDEX idx_ae_allocation (allocation_id),
    INDEX idx_ae_course (course_id),
    INDEX idx_ae_level (level_id),
    INDEX idx_ae_assessment (assessment_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Slot timing configurations per allocation.
-- Each schedule defines what durations, time windows, and date ranges are supported.
CREATE TABLE IF NOT EXISTS allocation_schedules (
    schedule_id BIGINT NOT NULL AUTO_INCREMENT,
    allocation_id BIGINT NOT NULL,
    slot_duration_minutes INT NOT NULL,
    daily_start_time TIME NOT NULL,
    daily_end_time TIME NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    booking_opens_at DATETIME NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NULL,
    PRIMARY KEY (schedule_id),
    CONSTRAINT fk_as_allocation FOREIGN KEY (allocation_id) REFERENCES venue_allocations(allocation_id) ON DELETE CASCADE,
    INDEX idx_as_allocation (allocation_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
