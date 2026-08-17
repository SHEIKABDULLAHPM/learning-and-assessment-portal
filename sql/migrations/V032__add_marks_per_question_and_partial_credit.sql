-- Marks per question: instructor-configured default for MCQ/Linux assessments.
-- Partial credit: instructor-configured marks for PARTIAL Linux task results.
ALTER TABLE assessments ADD COLUMN marks_per_question INT NULL;
ALTER TABLE assessments ADD COLUMN partial_credit INT NULL;
