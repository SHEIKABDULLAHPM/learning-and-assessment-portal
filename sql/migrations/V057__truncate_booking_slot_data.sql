-- V057: Truncate all booking slot data without removing structure
-- Removes rows from all booking-slot-related tables while preserving
-- table definitions, columns, indexes, FKs, enums, and auto-increment
-- sequences (reset to 1).

SET FOREIGN_KEY_CHECKS = 0;

TRUNCATE TABLE student_bookings;
TRUNCATE TABLE booking_slot_eligibilities;
TRUNCATE TABLE booking_slot_allocations;
TRUNCATE TABLE booking_slots;
TRUNCATE TABLE assessment_slots;

SET FOREIGN_KEY_CHECKS = 1;
