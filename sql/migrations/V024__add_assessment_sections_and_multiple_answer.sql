-- Assessment sections & multiple-answer MCQ support.
-- section_name: groups questions into named sections within an assessment
--   (MCQ sections, coding sections, or mixed). NULL defaults to the
--   assessment type name in the UI.
-- multiple_answer: marks an MCQ question as "select all that apply".
--   When true, correctAnswer stores a JSON array of option texts.
ALTER TABLE assessment_questions
    ADD COLUMN section_name VARCHAR(255) NULL,
    ADD COLUMN multiple_answer BOOLEAN NOT NULL DEFAULT FALSE;
