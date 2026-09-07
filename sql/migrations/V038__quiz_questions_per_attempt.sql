-- V038: Questions-Per-Attempt (QPA) for level quizzes
--
-- Historically a level quiz delivered its ENTIRE question pool to every
-- student, in a fixed order, and answers lived only in the browser — a refresh
-- or navigation discarded all progress, and a retake was not reproducible.
--
-- This migration adds:
--   1. quizzes.questions_per_attempt — instructor-configured number of questions
--      drawn per attempt. NULL/0 keeps the legacy behaviour (all questions).
--   2. quiz_attempt_questions        — the per-attempt frozen question set. Each
--      QuizAttempt records exactly which (random subset of) questions a student
--      was shown, in what order, plus the student's answer. Scoring is scoped to
--      this subset so a refresh/nav/re-entry serves the SAME questions and a
--      retake drawing a new subset is graded only against that subset.

-- ============================================================
-- 1. quizzes.questions_per_attempt
-- ============================================================
ALTER TABLE quizzes ADD COLUMN questions_per_attempt INT NULL;

-- 2. quizattempts.submitted_at — distinguishes an IN-PROGRESS attempt (created
--    when the student first opens the quiz, frozen question set persisted) from
--    a COMPLETED/SCORED one. NULL = still in progress; set = scored.
ALTER TABLE quizattempts ADD COLUMN submitted_at DATETIME NULL;

-- ============================================================
-- 3. quiz_attempt_questions
-- ============================================================
CREATE TABLE IF NOT EXISTS quiz_attempt_questions (
    id            BIGINT NOT NULL AUTO_INCREMENT,
    attempt_id    BIGINT NOT NULL,
    question_id   BIGINT NOT NULL,
    position      INT NOT NULL DEFAULT 0,
    student_answer TEXT NULL,

    PRIMARY KEY (id),
    UNIQUE KEY uq_qa_question (attempt_id, question_id),
    KEY idx_qaq_attempt (attempt_id),
    KEY idx_qaq_question (question_id),
    CONSTRAINT fk_qaq_attempt FOREIGN KEY (attempt_id) REFERENCES quizattempts (attempt_id) ON DELETE CASCADE,
    CONSTRAINT fk_qaq_question FOREIGN KEY (question_id) REFERENCES questions (question_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
