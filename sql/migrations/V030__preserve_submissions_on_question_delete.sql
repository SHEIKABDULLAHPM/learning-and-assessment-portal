-- V030: Deleting assessment questions must preserve submitted answers.
--
-- The assessment_submissions.question_id FK (NO ACTION / RESTRICT) previously
-- made "Delete All questions" fail with a 409 whenever students had answered,
-- because the question rows could not be removed while submissions referenced
-- them. This migration makes the link detachable:
--
--   1. question_id  -> NULL (submission no longer references the deleted question)
--   2. question_snapshot -> JSON copy of the question's display data, captured
--      at detach time so results/reports still render the historical answer.
--
-- The unique index (assessment_id, question_id, student_id) allows multiple
-- NULL question_id rows, so detached submissions never conflict.
--
-- Run manually when SPRING_JPA_HIBERNATE_DDL_AUTO=validate (the SchemaMigrationConfig
-- guard applies the same DDL automatically at startup).

ALTER TABLE assessment_submissions
    MODIFY COLUMN question_id BIGINT NULL;

ALTER TABLE assessment_submissions
    ADD COLUMN question_snapshot LONGTEXT NULL AFTER question_id;
