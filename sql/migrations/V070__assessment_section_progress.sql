-- V070: Per-section attempt clock (enforces assessment_sections.time_limit_minutes).
--
-- V069 made every section independently configurable, including time_limit_minutes.
-- That column was STORED BUT NEVER ENFORCED: the only clock in the system was the
-- assessment-wide attempt.deadline_at, so a section could cap nothing.
--
-- This migration adds the tracking table that makes the setting real. Time is
-- accrued SERVER-SIDE from last_entered_at to now whenever the student enters,
-- heartbeats in, or leaves a section, so the clock cannot be bypassed by editing
-- client state, changing the device clock, or replaying requests.
--
-- Design notes:
--   * one row per (attempt, section) — enforced by a unique key, so concurrent
--     heartbeats cannot create duplicate clocks.
--   * time_spent_seconds is the ACCUMULATED total across visits; leaving and
--     re-entering a section continues to draw from the same budget.
--   * last_entered_at is NULL while the student is outside the section, which is
--     what distinguishes "paused" from "running" and prevents idle time being
--     charged to the student after they navigate away.
--   * time_limit_expired is sticky: once the budget is spent the section stays
--     closed for the rest of the attempt, even if the total is exactly the limit.
--   * completed is derived from the section's answers, not from the clock, so
--     finishing early is always possible.
--   * ON DELETE CASCADE on both FKs keeps the row out of the way when an attempt
--     or a section is deleted.

CREATE TABLE IF NOT EXISTS assessment_section_progress (
    progress_id           BIGINT       NOT NULL AUTO_INCREMENT,
    attempt_id            BIGINT       NOT NULL,
    section_id            BIGINT       NOT NULL,
    time_spent_seconds    INT          NOT NULL DEFAULT 0,
    time_limit_expired    BOOLEAN      NOT NULL DEFAULT FALSE,
    completed             BOOLEAN      NOT NULL DEFAULT FALSE,
    last_entered_at       DATETIME     NULL,
    created_at            DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at            DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (progress_id),
    CONSTRAINT uq_section_progress_attempt_section UNIQUE (attempt_id, section_id),
    CONSTRAINT fk_section_progress_attempt
        FOREIGN KEY (attempt_id) REFERENCES assessment_attempts (attempt_id) ON DELETE CASCADE,
    CONSTRAINT fk_section_progress_section
        FOREIGN KEY (section_id) REFERENCES assessment_sections (section_id) ON DELETE CASCADE
);

-- Availability and "which sections did this student touch" are the only two read
-- paths, and both are scoped to the attempt.
CREATE INDEX idx_section_progress_attempt ON assessment_section_progress (attempt_id);
CREATE INDEX idx_section_progress_section ON assessment_section_progress (section_id, attempt_id);
