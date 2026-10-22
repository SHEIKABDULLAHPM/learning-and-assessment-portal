-- V075: proctoring violation evidence retention & cleanup.
--
-- Background
-- ----------
-- Violation EVIDENCE and violation FACTS live in one row today:
--
--   proctoring_violations
--     details         TEXT      (encrypted)
--     screenshot_data LONGTEXT  (encrypted, JSON {"webcam":..., "screen":...} base64;
--                                avg ~38 KB, max observed ~259 KB)
--
-- The only retention control was ProctoringService.purgeExpiredEvidence(): a daily
-- cron over the env property proctoring.evidence-retention-days (default 90) that
-- DELETED THE WHOLE ROW. That collapses two different lifetimes into one:
--
--   * the EVENT (type, severity, timestamp, confidence) — an audit fact that the
--     permanent attempt/report must keep counting after the image is gone;
--   * the EVIDENCE (screenshot + free-text detail) — a bulky artifact whose
--     retention an administrator must be able to shorten and tune.
--
-- It also had no hold, no dry-run, no batching, no cross-instance guard and no
-- index to scan on, so the delete was an unbounded full-table scan that loaded
-- every screenshot into memory.
--
-- What V075 adds
-- ---------------
-- 1. Durable FACTS on proctoring_sessions, so a report survives evidence removal:
--      violation_{low,medium,high,critical}_count  per-severity event counts
--      fullscreen_exit_count                       previously derived by counting rows
--      termination_reason_final / terminated_at / threshold_reached
--      evidence_purged_at                          set when the session's rows go
--      hold_until                                  legal-hold / review / appeal
--    These are ONLY backfilled the first time the columns are created (or, in the
--    idempotent catch-up below, for sessions whose counters are still all-zero and
--    which still have rows) — a later re-run can never lower a counter that the
--    application has been maintaining, because a maintained session has a non-zero
--    counter and a purged session has no rows left to count.
-- 2. proctoring_violations.evidence_stripped_at — the two-phase marker: screenshots
--    and details are nulled first (bulk UPDATE, never loaded into memory), the row
--    itself is deleted only after the longer log retention has elapsed.
-- 3. Admin-configurable retention on system_settings (single source of truth for
--    the admin UI), with the env property kept only as the seed/default.
-- 4. Indexes the cleanup actually needs: scanning on detected_at, and on the
--    (evidence_stripped_at, detected_at) pair for the delete phase.
--
-- Everything is additive and idempotent; ddl-auto=validate makes this file MANDATORY
-- before restarting a backend whose entities carry these fields.

SET @db = DATABASE();

-- ── 1. proctoring_sessions: durable facts ─────────────────────────────────────

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'proctoring_sessions'
              AND COLUMN_NAME = 'violation_low_count');
SET @sql = IF(@col = 0,
    'ALTER TABLE proctoring_sessions ADD COLUMN violation_low_count INT NOT NULL DEFAULT 0',
    'SELECT 1');
PREPARE s1 FROM @sql; EXECUTE s1; DEALLOCATE PREPARE s1;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'proctoring_sessions'
              AND COLUMN_NAME = 'violation_medium_count');
SET @sql = IF(@col = 0,
    'ALTER TABLE proctoring_sessions ADD COLUMN violation_medium_count INT NOT NULL DEFAULT 0',
    'SELECT 1');
PREPARE s2 FROM @sql; EXECUTE s2; DEALLOCATE PREPARE s2;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'proctoring_sessions'
              AND COLUMN_NAME = 'violation_high_count');
SET @sql = IF(@col = 0,
    'ALTER TABLE proctoring_sessions ADD COLUMN violation_high_count INT NOT NULL DEFAULT 0',
    'SELECT 1');
PREPARE s3 FROM @sql; EXECUTE s3; DEALLOCATE PREPARE s3;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'proctoring_sessions'
              AND COLUMN_NAME = 'violation_critical_count');
SET @sql = IF(@col = 0,
    'ALTER TABLE proctoring_sessions ADD COLUMN violation_critical_count INT NOT NULL DEFAULT 0',
    'SELECT 1');
PREPARE s4 FROM @sql; EXECUTE s4; DEALLOCATE PREPARE s4;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'proctoring_sessions'
              AND COLUMN_NAME = 'fullscreen_exit_count');
SET @sql = IF(@col = 0,
    'ALTER TABLE proctoring_sessions ADD COLUMN fullscreen_exit_count INT NULL',
    'SELECT 1');
PREPARE s5 FROM @sql; EXECUTE s5; DEALLOCATE PREPARE s5;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'proctoring_sessions'
              AND COLUMN_NAME = 'termination_reason_final');
SET @sql = IF(@col = 0,
    'ALTER TABLE proctoring_sessions ADD COLUMN termination_reason_final VARCHAR(64) NULL',
    'SELECT 1');
PREPARE s6 FROM @sql; EXECUTE s6; DEALLOCATE PREPARE s6;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'proctoring_sessions'
              AND COLUMN_NAME = 'terminated_at');
SET @sql = IF(@col = 0,
    'ALTER TABLE proctoring_sessions ADD COLUMN terminated_at DATETIME NULL',
    'SELECT 1');
PREPARE s7 FROM @sql; EXECUTE s7; DEALLOCATE PREPARE s7;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'proctoring_sessions'
              AND COLUMN_NAME = 'threshold_reached');
SET @sql = IF(@col = 0,
    'ALTER TABLE proctoring_sessions ADD COLUMN threshold_reached TINYINT(1) NOT NULL DEFAULT 0',
    'SELECT 1');
PREPARE s8 FROM @sql; EXECUTE s8; DEALLOCATE PREPARE s8;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'proctoring_sessions'
              AND COLUMN_NAME = 'evidence_purged_at');
SET @sql = IF(@col = 0,
    'ALTER TABLE proctoring_sessions ADD COLUMN evidence_purged_at DATETIME NULL',
    'SELECT 1');
PREPARE s9 FROM @sql; EXECUTE s9; DEALLOCATE PREPARE s9;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'proctoring_sessions'
              AND COLUMN_NAME = 'hold_until');
SET @sql = IF(@col = 0,
    'ALTER TABLE proctoring_sessions ADD COLUMN hold_until DATETIME NULL',
    'SELECT 1');
PREPARE s10 FROM @sql; EXECUTE s10; DEALLOCATE PREPARE s10;

-- ── 2. proctoring_violations: two-phase marker ────────────────────────────────

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'proctoring_violations'
              AND COLUMN_NAME = 'evidence_stripped_at');
SET @sql = IF(@col = 0,
    'ALTER TABLE proctoring_violations ADD COLUMN evidence_stripped_at DATETIME NULL',
    'SELECT 1');
PREPARE s11 FROM @sql; EXECUTE s11; DEALLOCATE PREPARE s11;

-- ── 3. system_settings: admin-configurable retention ─────────────────────────

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'system_settings'
              AND COLUMN_NAME = 'proctoring_evidence_retention_days');
SET @sql = IF(@col = 0,
    'ALTER TABLE system_settings ADD COLUMN proctoring_evidence_retention_days INT NOT NULL DEFAULT 90',
    'SELECT 1');
PREPARE s12 FROM @sql; EXECUTE s12; DEALLOCATE PREPARE s12;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'system_settings'
              AND COLUMN_NAME = 'proctoring_log_retention_days');
SET @sql = IF(@col = 0,
    'ALTER TABLE system_settings ADD COLUMN proctoring_log_retention_days INT NOT NULL DEFAULT 90',
    'SELECT 1');
PREPARE s13 FROM @sql; EXECUTE s13; DEALLOCATE PREPARE s13;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'system_settings'
              AND COLUMN_NAME = 'proctoring_evidence_cleanup_enabled');
SET @sql = IF(@col = 0,
    'ALTER TABLE system_settings ADD COLUMN proctoring_evidence_cleanup_enabled TINYINT(1) NOT NULL DEFAULT 1',
    'SELECT 1');
PREPARE s14 FROM @sql; EXECUTE s14; DEALLOCATE PREPARE s14;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'system_settings'
              AND COLUMN_NAME = 'proctoring_evidence_cleanup_dry_run');
SET @sql = IF(@col = 0,
    'ALTER TABLE system_settings ADD COLUMN proctoring_evidence_cleanup_dry_run TINYINT(1) NOT NULL DEFAULT 0',
    'SELECT 1');
PREPARE s15 FROM @sql; EXECUTE s15; DEALLOCATE PREPARE s15;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'system_settings'
              AND COLUMN_NAME = 'proctoring_evidence_cleanup_batch');
SET @sql = IF(@col = 0,
    'ALTER TABLE system_settings ADD COLUMN proctoring_evidence_cleanup_batch INT NOT NULL DEFAULT 500',
    'SELECT 1');
PREPARE s16 FROM @sql; EXECUTE s16; DEALLOCATE PREPARE s16;

-- A missing settings row would make every read fall back to defaults. Row id=1 has
-- always existed (enable_self_registration), so this is a no-op on a live DB and a
-- safety net on a schema that was rebuilt without the seed.
SET @row = (SELECT COUNT(*) FROM system_settings WHERE id = 1);
SET @sql = IF(@row = 0,
    CONCAT('INSERT INTO system_settings (id, enable_google_auth, enable_self_registration, booking_slot_cleanup_hours) ',
           'VALUES (1, 0, 1, 24) ON DUPLICATE KEY UPDATE id = id'),
    'SELECT 1');
PREPARE s17 FROM @sql; EXECUTE s17; DEALLOCATE PREPARE s17;

-- ── 4. indexes the cleanup scans on ───────────────────────────────────────────

SET @idx = (SELECT COUNT(*) FROM information_schema.STATISTICS
            WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'proctoring_violations'
              AND INDEX_NAME = 'idx_violation_detected');
SET @sql = IF(@idx = 0,
    'CREATE INDEX idx_violation_detected ON proctoring_violations (detected_at)',
    'SELECT 1');
PREPARE s18 FROM @sql; EXECUTE s18; DEALLOCATE PREPARE s18;

SET @idx = (SELECT COUNT(*) FROM information_schema.STATISTICS
            WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'proctoring_violations'
              AND INDEX_NAME = 'idx_violation_cleanup');
SET @sql = IF(@idx = 0,
    'CREATE INDEX idx_violation_cleanup ON proctoring_violations (evidence_stripped_at, detected_at)',
    'SELECT 1');
PREPARE s19 FROM @sql; EXECUTE s19; DEALLOCATE PREPARE s19;

-- ── 5. backfill (safe to re-run: only sessions that still have rows and whose
--       counters were never maintained) ────────────────────────────────────────

-- Per-severity event counts + fullscreen exits, derived from the rows that are
-- still present. A session the application has already maintained has a non-zero
-- counter (excluded by the WHERE), and a session whose evidence was purged has no
-- rows left to join (LEFT JOIN yields NULL → excluded), so neither can be lowered.
-- Join on proctoring_sessions.ID: proctoring_violations.session_id is the NUMERIC
-- foreign key to the PK (BIGINT), not the varchar session_id business key.
UPDATE proctoring_sessions s
LEFT JOIN (
    SELECT session_id,
           COALESCE(SUM(UPPER(severity) = 'LOW'), 0)      AS c_low,
           COALESCE(SUM(UPPER(severity) = 'MEDIUM'), 0)    AS c_medium,
           COALESCE(SUM(UPPER(severity) = 'HIGH'), 0)      AS c_high,
           COALESCE(SUM(UPPER(severity) = 'CRITICAL'), 0)  AS c_critical,
           COALESCE(SUM(UPPER(violation_type) IN ('FULLSCREEN_EXIT_DETECTED', 'FULLSCREEN_EXIT')), 0) AS c_fullscreen
    FROM proctoring_violations
    GROUP BY session_id
) v ON v.session_id = s.id
SET s.violation_low_count     = COALESCE(v.c_low, 0),
    s.violation_medium_count   = COALESCE(v.c_medium, 0),
    s.violation_high_count     = COALESCE(v.c_high, 0),
    s.violation_critical_count = COALESCE(v.c_critical, 0),
    s.fullscreen_exit_count    = COALESCE(v.c_fullscreen, s.fullscreen_exit_count)
WHERE v.session_id IS NOT NULL
  AND s.violation_low_count = 0
  AND s.violation_medium_count = 0
  AND s.violation_high_count = 0
  AND s.violation_critical_count = 0;

-- Termination facts for already-terminated sessions. Legacy rows only: a live
-- session has these written by terminateSessionWithReason. threshold_reached is
-- NOT invented for history — it is only set when the recorded reason names a
-- violation-limit termination.
UPDATE proctoring_sessions
SET termination_reason_final = COALESCE(termination_reason_final, rejection_reason),
    terminated_at            = COALESCE(terminated_at, ended_at, rejected_at)
WHERE status = 'TERMINATED'
  AND termination_reason_final IS NULL;

UPDATE proctoring_sessions
SET threshold_reached = 1
WHERE status = 'TERMINATED'
  AND threshold_reached = 0
  AND termination_reason_final IN (
      'AI_VIOLATION_DETECTED',
      'AUDIO_VIOLATION_DETECTED',
      'POLICY_MAX_VIOLATIONS_REACHED',
      'TAB_SWITCH_LIMIT_REACHED',
      'RISK_THRESHOLD_REACHED'
  );
