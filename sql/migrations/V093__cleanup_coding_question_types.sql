-- Fix coding and linux questions that were erroneously tagged with MCQ question_type
-- Coding and Linux questions do not have selectable options and are evaluated
-- by code execution or verification scripts, not by multiple-choice answers.
UPDATE assessment_questions
SET question_type = NULL
WHERE (options_json IS NULL OR options_json = '' OR options_json = '[]')
  AND (question_type IS NOT NULL AND question_type != 'FILL_BLANK');

