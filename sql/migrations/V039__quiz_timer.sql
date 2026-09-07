-- V039: Secure quiz timer + server-authoritative start/end
--
-- Adds an instructor-configured quiz time limit and per-attempt timer so a
-- quiz attempt has a true start (first open) and a server-enforced end
-- (deadline). Re-entry reuses the SAME in-progress attempt and its original
-- timer, so a refresh cannot extend or reset the clock. The backend rejects
-- submissions past the deadline (auto-end) rather than trusting the browser.

-- 1. quizzes.duration_minutes — quiz time limit in minutes (NULL/0 = unlimited)
ALTER TABLE quizzes ADD COLUMN duration_minutes INT NULL;

-- 2. quizattempts.started_at / deadline_at — per-attempt timer origin + end
ALTER TABLE quizattempts ADD COLUMN started_at DATETIME NULL;
ALTER TABLE quizattempts ADD COLUMN deadline_at DATETIME NULL;
