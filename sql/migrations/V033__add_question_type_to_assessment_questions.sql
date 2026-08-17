-- Add explicit question_type column to assessment_questions.
-- Backfills from the legacy multipleAnswer boolean:
--   multipleAnswer = true  → MULTIPLE_ANSWER
--   has options            → SINGLE_ANSWER
--   else                   → NULL (coding/linux, no change)

ALTER TABLE assessment_questions
  ADD COLUMN question_type VARCHAR(30) NULL;

-- Backfill MULTIPLE_ANSWER
UPDATE assessment_questions
  SET question_type = 'MULTIPLE_ANSWER'
  WHERE multiple_answer = TRUE AND question_type IS NULL;

-- Backfill SINGLE_ANSWER (has JSON options array → single-answer MCQ)
UPDATE assessment_questions
  SET question_type = 'SINGLE_ANSWER'
  WHERE question_type IS NULL
    AND options_json IS NOT NULL
    AND options_json != '[]';

-- Add a unique index to prevent duplicate question types per assessment (optional safety)
-- Not adding yet since FILL_BLANK and coding questions share assessments freely.
