-- V028: Add negative marking + per-attempt question count to assessments.
--
-- negative_marking: % of a question's marks deducted for a WRONG MCQ answer
--   (0 = no negative marking, the default). Applied at finish time in
--   AssessmentService.scoreLatestSubmissions; a wrong answer scores
--   -negativeMarking instead of 0.
-- question_count: how many questions are randomly drawn (per student, from the
--   question bank) when the student opens the exam. NULL = present every
--   question (MCQ/Linux) or the legacy 1-EASY + 1-MEDIUM draw (coding).
--
--   mysql -u root -p learning_assessment_portal < sql/migrations/V028__add_negative_marking_and_question_count.sql
--   (or restore from a dump and re-run; the SchemaMigrationConfig guard also
--    creates these columns automatically at startup)
ALTER TABLE assessments
  ADD COLUMN negative_marking INT NOT NULL DEFAULT 0,
  ADD COLUMN question_count INT NULL;
