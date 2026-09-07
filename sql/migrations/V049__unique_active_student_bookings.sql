-- V049: Prevent duplicate ACTIVE student bookings per (student, assessment).
--
-- Enforces §16 (duplicate booking prevention) at the database level so that even
-- two fully concurrent Book Slot requests cannot create a duplicate active booking
-- for the same student + assessment. Uses the standard MySQL pattern of a UNIQUE
-- index over a generated column: the column is a concrete key for active statuses
-- and NULL otherwise, and NULL values never collide in a unique index. This keeps
-- historical/expired/cancelled rows non-blocking, so a student can re-book after a
-- prior booking lapses, while still making duplicate ACTIVE bookings impossible.

ALTER TABLE student_bookings
    ADD COLUMN active_booking_key VARCHAR(64)
        GENERATED ALWAYS AS (
            CASE status
                WHEN 'BOOKED'      THEN CONCAT(student_id, ':', assessment_id)
                WHEN 'CONFIRMED'   THEN CONCAT(student_id, ':', assessment_id)
                WHEN 'CHECKED_IN'  THEN CONCAT(student_id, ':', assessment_id)
                WHEN 'IN_PROGRESS' THEN CONCAT(student_id, ':', assessment_id)
                ELSE NULL
            END
        ) STORED;

ALTER TABLE student_bookings
    ADD CONSTRAINT uq_student_bookings_active
        UNIQUE INDEX (active_booking_key);