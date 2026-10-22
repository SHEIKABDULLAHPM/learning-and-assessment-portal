-- ============================================================================
-- V082: retire the proctoring-session APPROVAL state machine
-- ============================================================================
-- The separate instructor approval of a proctoring session was removed. A
-- session is now created in the "setup complete, ready to launch" state
-- (APPROVED) and the student's eligibility to launch is decided SOLELY by the
-- assessment attendance roll call (assessment_attendance.status = PRESENT),
-- which lives under Live Monitoring -> Assessment Attendances.
--
-- This migration aligns the DATABASE with the code:
--
--   1. `status` loses the 'PENDING_APPROVAL' value. Any historical row in that
--      state was a session whose setup had finished but whose approval had not
--      arrived — exactly what APPROVED means now — so it is mapped to APPROVED.
--      No row is deleted and no other status is touched.
--
--   2. `approval_status` is DEPRECATED: the code no longer maps or writes it.
--      The column and its values are kept so historical rows keep their data
--      intact, but it gets an explicit DEFAULT and a comment saying so, so the
--      behaviour no longer relies on MySQL's implicit enum default.
--
-- Idempotent: re-running is a no-op.

-- 1. Map the retired state onto its successor (no rows are deleted).
UPDATE proctoring_sessions
SET status = 'APPROVED'
WHERE status = 'PENDING_APPROVAL';

-- 2. Drop 'PENDING_APPROVAL' from the status enum.
ALTER TABLE proctoring_sessions
    MODIFY COLUMN status ENUM('APPROVED','COMPLETED','ENDED','INVALIDATED',
                              'IN_PROGRESS','RECONNECTED','REJECTED','TERMINATED')
        NOT NULL DEFAULT 'APPROVED';

-- 3. Mark the approval columns deprecated without losing their values.
ALTER TABLE proctoring_sessions
    MODIFY COLUMN approval_status ENUM('APPROVED','PENDING','REJECTED')
        NOT NULL DEFAULT 'APPROVED'
        COMMENT 'DEPRECATED: the session-approval step was removed; attendance is the single source of truth. Kept for historical rows only.';

ALTER TABLE proctoring_sessions
    MODIFY COLUMN approved_by INT NULL
        COMMENT 'DEPRECATED: no session is approved by an instructor any more.';

ALTER TABLE proctoring_sessions
    MODIFY COLUMN approved_at DATETIME(6) NULL
        COMMENT 'DEPRECATED: no session is approved by an instructor any more.';
