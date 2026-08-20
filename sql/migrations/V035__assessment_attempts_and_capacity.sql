-- V035: Per-student AssessmentAttempt lifecycle + per-slot booking capacity.
--
-- Until this migration the exam had NO attempt entity: attempts were inferred
-- from `assessment_results.attempt_number` and consumed booking slots, reattempt
-- (ALLOW_REATTEMPT) DELETED the previous result + all submissions, and booking
-- capacity was a single global `assessments.total_slots` shared by every window.
--
-- This migration introduces:
--   1. assessment_attempts        — the central lifecycle record: attempt
--      number, booking ref, start/deadline/submit/evaluate/complete timestamps,
--      per-attempt frozen question set, device/session binding, parent link for
--      non-destructive reattempts (parent_attempt_id), and a pointer to the
--      finished result. Never deleted on reattempt/override.
--   2. assessments.capacity_per_slot — nullable per-window capacity. NULL keeps
--      the legacy behavior (global total_slots used as the per-window cap); a
--      value overrides it per time window.
--   3. attempt_id on submission/result/session rows so every artifact is scoped
--      to exactly one attempt (a reattempt never mixes data from prior tries).
--
-- Backfill: one COMPLETED attempt row per existing assessment_results row, with
-- submissions/results/sessions attached to their attempt.

CREATE TABLE IF NOT EXISTS assessment_attempts (
    attempt_id BIGINT NOT NULL AUTO_INCREMENT,
    assessment_id BIGINT NOT NULL,
    student_id INT NOT NULL,
    attempt_number INT NOT NULL,
    status VARCHAR(32) NOT NULL,
    slot_id BIGINT NULL,
    parent_attempt_id BIGINT NULL,
    question_set_json LONGTEXT NULL,
    device_hash VARCHAR(128) NULL,
    session_token_hash VARCHAR(128) NULL,
    result_id BIGINT NULL,
    booked_at DATETIME NULL,
    started_at DATETIME NULL,
    deadline_at DATETIME NULL,
    submitted_at DATETIME NULL,
    evaluated_at DATETIME NULL,
    completed_at DATETIME NULL,
    PRIMARY KEY (attempt_id),
    UNIQUE KEY uq_attempt (assessment_id, student_id, attempt_number),
    KEY idx_attempt_student (student_id),
    KEY idx_attempt_slot (slot_id),
    KEY idx_attempt_status (status),
    CONSTRAINT fk_attempt_assessment FOREIGN KEY (assessment_id) REFERENCES assessments (assessment_id) ON DELETE CASCADE,
    CONSTRAINT fk_attempt_student FOREIGN KEY (student_id) REFERENCES users (user_id) ON DELETE CASCADE,
    CONSTRAINT fk_attempt_slot FOREIGN KEY (slot_id) REFERENCES assessment_slots (slot_id) ON DELETE SET NULL,
    CONSTRAINT fk_attempt_parent FOREIGN KEY (parent_attempt_id) REFERENCES assessment_attempts (attempt_id) ON DELETE SET NULL,
    CONSTRAINT fk_attempt_result FOREIGN KEY (result_id) REFERENCES assessment_results (result_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 2. Per-window booking capacity (NULL = legacy global total_slots behaviour).
ALTER TABLE assessments ADD COLUMN capacity_per_slot INT NULL;

-- 3. Attempt-scoped artifacts.
ALTER TABLE assessment_submissions ADD COLUMN attempt_id BIGINT NULL;
ALTER TABLE assessment_results ADD COLUMN attempt_id BIGINT NULL;
ALTER TABLE proctoring_sessions ADD COLUMN attempt_id BIGINT NULL;

-- Backfill: one attempt row per result, then attach artifacts to their attempt.
INSERT INTO assessment_attempts
    (assessment_id, student_id, attempt_number, status, result_id, completed_at, submitted_at, evaluated_at, booked_at)
SELECT r.assessment_id, r.student_id, r.attempt_number, 'COMPLETED', r.result_id,
       r.completed_at, r.completed_at, r.completed_at, r.completed_at
FROM assessment_results r
WHERE NOT EXISTS (
    SELECT 1 FROM assessment_attempts a
    WHERE a.assessment_id = r.assessment_id AND a.student_id = r.student_id
      AND a.attempt_number = r.attempt_number
);

UPDATE assessment_submissions s
JOIN (
    SELECT s2.submission_id, MAX(a.attempt_id) AS attempt_id
    FROM assessment_submissions s2
    JOIN assessment_results r ON r.assessment_id = s2.assessment_id AND r.student_id = s2.student_id
    JOIN assessment_attempts a ON a.assessment_id = r.assessment_id
      AND a.student_id = r.student_id AND a.attempt_number = r.attempt_number
    GROUP BY s2.submission_id
) x ON x.submission_id = s.submission_id
SET s.attempt_id = x.attempt_id;

UPDATE assessment_results r
JOIN assessment_attempts a ON a.assessment_id = r.assessment_id
  AND a.student_id = r.student_id AND a.attempt_number = r.attempt_number
SET r.attempt_id = a.attempt_id;

UPDATE proctoring_sessions ps
JOIN (
    SELECT ps2.session_id, MAX(a.attempt_id) AS attempt_id
    FROM proctoring_sessions ps2
    JOIN assessment_results r ON r.assessment_id = ps2.assessment_id AND r.student_id = ps2.student_id
    JOIN assessment_attempts a ON a.assessment_id = r.assessment_id
      AND a.student_id = r.student_id AND a.attempt_number = r.attempt_number
    GROUP BY ps2.session_id
) x ON x.session_id = ps.session_id
SET ps.attempt_id = x.attempt_id;

-- Submissions are now scoped per attempt, so idempotency is (assessment,
-- question, student, attempt) — the old cross-attempt index would collide when a
-- reattempt saves the same question. Drop it and recreate attempt-scoped.
ALTER TABLE assessment_submissions DROP INDEX uq_assessment_submissions_question;
ALTER TABLE assessment_submissions ADD UNIQUE INDEX uq_assessment_submissions_attempt_question
    (assessment_id, question_id, student_id, attempt_id);