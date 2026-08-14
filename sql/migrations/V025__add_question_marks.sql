-- Per-question marks for bulk-uploaded questions (Linux Script format).
-- Each question is worth `marks` points; defaults to 1 so existing
-- questions keep the previous equal-weight scoring.
ALTER TABLE assessment_questions
    ADD COLUMN marks INT NOT NULL DEFAULT 1;
