-- Course.courseId used a bare @GeneratedValue (GenerationType.AUTO) while every
-- other entity uses GenerationType.IDENTITY. On MySQL that made Hibernate emulate
-- a sequence through the `courses_seq` table AND leave `courses.course_id` without
-- AUTO_INCREMENT, so newly created courses were assigned negative IDs
-- (-28, -27, ...) instead of the next positive key.
--
-- Fix: align the column with the entity (and every other table) by making it a
-- real MySQL auto-increment key, then drop the now-unused emulation table.
-- Existing rows are preserved; MySQL seeds the next value from MAX(course_id) + 1.
--
-- course_id is referenced by 12 foreign keys, and MySQL refuses MODIFY on an
-- FK-referenced column while checks are enabled (error 1833). Adding
-- AUTO_INCREMENT does not change the FK-compatible type, so the checks are
-- suspended for this single DDL only.

SET FOREIGN_KEY_CHECKS = 0;

ALTER TABLE courses
    MODIFY COLUMN course_id INT NOT NULL AUTO_INCREMENT;

SET FOREIGN_KEY_CHECKS = 1;

DROP TABLE IF EXISTS courses_seq;
