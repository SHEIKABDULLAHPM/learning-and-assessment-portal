-- V094: Add instructor assignment to booking_slots
ALTER TABLE booking_slots
    ADD COLUMN instructor_id INT NULL,
    ADD CONSTRAINT fk_booking_slot_instructor FOREIGN KEY (instructor_id) REFERENCES users(user_id) ON DELETE SET NULL;

