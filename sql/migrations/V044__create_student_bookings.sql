-- V044: Create student_bookings table.
-- Individual student booking records that replace assessment_slots for
-- the booking flow. Downstream systems (proctoring, attempts, results)
-- will reference this table instead of assessment_slots.

CREATE TABLE IF NOT EXISTS student_bookings (
    booking_id BIGINT NOT NULL AUTO_INCREMENT,
    slot_id BIGINT NOT NULL,
    student_id INT NOT NULL,
    assessment_id BIGINT NOT NULL,
    course_id INT NOT NULL,
    level_id BIGINT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'BOOKED',
    booked_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NULL,
    PRIMARY KEY (booking_id),
    CONSTRAINT fk_sb_slot FOREIGN KEY (slot_id) REFERENCES booking_slots(slot_id),
    CONSTRAINT fk_sb_student FOREIGN KEY (student_id) REFERENCES users(user_id),
    CONSTRAINT fk_sb_assessment FOREIGN KEY (assessment_id) REFERENCES assessments(assessment_id),
    CONSTRAINT fk_sb_course FOREIGN KEY (course_id) REFERENCES courses(course_id),
    CONSTRAINT fk_sb_level FOREIGN KEY (level_id) REFERENCES course_levels(level_id) ON DELETE SET NULL,
    INDEX idx_sb_slot (slot_id),
    INDEX idx_sb_student (student_id),
    INDEX idx_sb_assessment (assessment_id),
    INDEX idx_sb_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Unique index: one active booking per (student, assessment).
-- Uses a conditional approach — MySQL doesn't support partial unique indexes,
-- so we enforce this at the application level and use a composite index for query performance.
CREATE INDEX idx_sb_student_assessment ON student_bookings(student_id, assessment_id, status);
