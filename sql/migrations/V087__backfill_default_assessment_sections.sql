-- ============================================================================
-- V087: Backfill one default section per assessment (INS-12)
-- ============================================================================
-- Background
-- ----------
-- The multi-section model's invariant is "every assessment has at least one section",
-- and `AssessmentSectionService#getSections` used to establish it by INSERTING the
-- default section when it found none. That made `GET /api/assessments/{id}/sections` a
-- write operation: it could not run in a read-only transaction or against a read-only
-- replica, and the insert was invisible in any audit trail.
--
-- The invariant is now created on the write path (`AssessmentSectionService#
-- ensureDefaultSection`, called from assessment creation and every import path). This
-- migration backfills assessments that predate it.
--
-- The older backfill inside `SchemaMigrationConfig` was gated on
-- `EXISTS (assessment_questions ...)` and lived inside the file's single big try, so an
-- earlier failing statement skipped it — which is how a database can hold 123
-- assessments and zero sections. This one is unconditional (an assessment with no
-- questions still owns one section) and idempotent.
--
-- Idempotent: re-running inserts nothing.

INSERT INTO assessment_sections
    (assessment_id, title, display_order, category_id, type_id, navigation_mode, enabled, created_at)
SELECT a.assessment_id,
       LEFT(COALESCE(NULLIF(TRIM(a.title), ''), 'Assessment'), 200),
       1,
       a.category_id,
       a.type_id,
       'FREE',
       TRUE,
       NOW()
FROM assessments a
WHERE NOT EXISTS (
    SELECT 1 FROM assessment_sections s WHERE s.assessment_id = a.assessment_id
);
