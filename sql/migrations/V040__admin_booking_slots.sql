-- V040: Admin-managed shared-capacity booking slots.
-- A bookable time window (COMMON scope when course_id is NULL, COURSE scope when set)
-- with server-authoritative capacity and lifecycle. This is a SEPARATE aggregate from
-- the per-student assessment_slots rows; booking one of these creates the per-student
-- assessment_slots row the downstream proctoring/attempt/result flows depend on, and
-- increments booked_count in the same transaction.
CREATE TABLE IF NOT EXISTS booking_slots (
    booking_slot_id BIGINT NOT NULL AUTO_INCREMENT,
    course_id INT NULL,
    scope VARCHAR(20) NOT NULL DEFAULT 'COMMON',
    start_datetime DATETIME NOT NULL,
    duration_minutes INT NOT NULL,
    end_datetime DATETIME NOT NULL,
    capacity INT NOT NULL,
    booked_count INT NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NULL,
    PRIMARY KEY (booking_slot_id),
    KEY idx_bs_course (course_id),
    KEY idx_bs_status (status),
    KEY idx_bs_start (start_datetime),
    CONSTRAINT fk_bs_course FOREIGN KEY (course_id) REFERENCES courses (course_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
