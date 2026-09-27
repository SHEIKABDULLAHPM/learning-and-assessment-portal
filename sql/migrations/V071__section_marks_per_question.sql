-- V071: Add marks_per_question to assessment_sections.
--
-- A multi-section assessment has independently configured sections. Each section
-- needs its own marks-per-question so that e.g. Coding = 50 marks/question and
-- MCQ = 1 mark/question can coexist in the same paper. NULL means "inherit each
-- question's own marks" (the existing behaviour for single-section papers).

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
          WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_sections'
            AND COLUMN_NAME = 'marks_per_question');
SET @sql = IF(@c = 0, 'ALTER TABLE assessment_sections ADD COLUMN marks_per_question INT NULL', 'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;
