-- V037: Level-wise Learning and Assessment Flow
--
-- Adds the structured level progression system:
--   1. course_levels           — ordered levels per course with configuration
--   2. level_progress          — per-student progress through each level
--   3. reattempt_requests      — student request flow for failed assessment reattempts
--   4. level_id FK columns on  — modules, quizzes, assessments, quiz_attempts
--
-- Existing data is NOT touched: all new columns are nullable so legacy rows
-- (course→module→quiz→assessment without levels) keep working unchanged.

-- ============================================================
-- 1. course_levels
-- ============================================================
CREATE TABLE IF NOT EXISTS course_levels (
    level_id        BIGINT NOT NULL AUTO_INCREMENT,
    course_id       INT NOT NULL,
    level_number    INT NOT NULL,
    title           VARCHAR(255) NOT NULL,
    description     TEXT NULL,
    status          VARCHAR(30) NOT NULL DEFAULT 'DRAFT',

    -- Level configuration
    pass_marks      INT NOT NULL DEFAULT 60,
    attempt_limit   INT NULL,
    requires_approval TINYINT(1) NOT NULL DEFAULT 0,
    quiz_pass_percent DOUBLE NOT NULL DEFAULT 60.0,

    -- Timestamps
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME NULL,

    PRIMARY KEY (level_id),
    UNIQUE KEY uq_course_level_number (course_id, level_number),
    KEY idx_course_levels_course (course_id),
    CONSTRAINT fk_course_levels_course FOREIGN KEY (course_id) REFERENCES courses (course_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================
-- 2. level_progress
-- ============================================================
CREATE TABLE IF NOT EXISTS level_progress (
    id              BIGINT NOT NULL AUTO_INCREMENT,
    level_id        BIGINT NOT NULL,
    student_id      INT NOT NULL,
    course_id       INT NOT NULL,

    -- Per-phase status
    learning_status  VARCHAR(20) NOT NULL DEFAULT 'NOT_STARTED',
    quiz_status      VARCHAR(20) NOT NULL DEFAULT 'LOCKED',
    assessment_status VARCHAR(20) NOT NULL DEFAULT 'LOCKED',

    -- Overall
    level_status     VARCHAR(30) NOT NULL DEFAULT 'LOCKED',
    overall_status   VARCHAR(30) NOT NULL DEFAULT 'NOT_STARTED',

    -- Timestamps
    created_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       DATETIME NULL,
    completed_at     DATETIME NULL,

    PRIMARY KEY (id),
    UNIQUE KEY uq_level_progress (level_id, student_id),
    KEY idx_lp_student (student_id),
    KEY idx_lp_course (course_id),
    KEY idx_lp_level_status (level_id, level_status),
    CONSTRAINT fk_lp_level FOREIGN KEY (level_id) REFERENCES course_levels (level_id) ON DELETE CASCADE,
    CONSTRAINT fk_lp_student FOREIGN KEY (student_id) REFERENCES users (user_id) ON DELETE CASCADE,
    CONSTRAINT fk_lp_course FOREIGN KEY (course_id) REFERENCES courses (course_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================
-- 3. reattempt_requests
-- ============================================================
CREATE TABLE IF NOT EXISTS reattempt_requests (
    request_id      BIGINT NOT NULL AUTO_INCREMENT,
    student_id      INT NOT NULL,
    course_id       INT NOT NULL,
    level_id        BIGINT NOT NULL,
    assessment_id   BIGINT NOT NULL,

    reason          TEXT NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING',

    reviewed_by     INT NULL,
    review_comment  TEXT NULL,
    reviewed_at     DATETIME NULL,

    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

    PRIMARY KEY (request_id),
    KEY idx_rr_student (student_id),
    KEY idx_rr_level (level_id),
    KEY idx_rr_status (status),
    CONSTRAINT fk_rr_student FOREIGN KEY (student_id) REFERENCES users (user_id) ON DELETE CASCADE,
    CONSTRAINT fk_rr_course FOREIGN KEY (course_id) REFERENCES courses (course_id) ON DELETE CASCADE,
    CONSTRAINT fk_rr_level FOREIGN KEY (level_id) REFERENCES course_levels (level_id) ON DELETE CASCADE,
    CONSTRAINT fk_rr_assessment FOREIGN KEY (assessment_id) REFERENCES assessments (assessment_id) ON DELETE CASCADE,
    CONSTRAINT fk_rr_reviewer FOREIGN KEY (reviewed_by) REFERENCES users (user_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================
-- 4. Add level_id FK to existing tables (nullable for backward compat)
-- ============================================================
ALTER TABLE modules     ADD COLUMN level_id BIGINT NULL;
ALTER TABLE quizzes     ADD COLUMN level_id BIGINT NULL;
ALTER TABLE assessments ADD COLUMN level_id BIGINT NULL;
ALTER TABLE quizattempts ADD COLUMN level_id BIGINT NULL;
ALTER TABLE quizattempts ADD COLUMN course_id INT NULL;

-- Add FK constraints
ALTER TABLE modules     ADD CONSTRAINT fk_modules_level FOREIGN KEY (level_id) REFERENCES course_levels (level_id) ON DELETE SET NULL;
ALTER TABLE quizzes     ADD CONSTRAINT fk_quizzes_level FOREIGN KEY (level_id) REFERENCES course_levels (level_id) ON DELETE SET NULL;
ALTER TABLE assessments ADD CONSTRAINT fk_assessments_level FOREIGN KEY (level_id) REFERENCES course_levels (level_id) ON DELETE SET NULL;
ALTER TABLE quizattempts ADD CONSTRAINT fk_qa_level FOREIGN KEY (level_id) REFERENCES course_levels (level_id) ON DELETE SET NULL;
ALTER TABLE quizattempts ADD CONSTRAINT fk_qa_course FOREIGN KEY (course_id) REFERENCES courses (course_id) ON DELETE SET NULL;

-- Add indexes for level-scoped queries
ALTER TABLE modules     ADD INDEX idx_modules_level (level_id);
ALTER TABLE quizzes     ADD INDEX idx_quizzes_level (level_id);
ALTER TABLE assessments ADD INDEX idx_assessments_level (level_id);
ALTER TABLE quizattempts ADD INDEX idx_qa_level (level_id);
ALTER TABLE quizattempts ADD INDEX idx_qa_course (course_id);
