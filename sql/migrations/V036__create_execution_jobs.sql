-- V036: Execution Jobs table for centralized async execution architecture
-- Routes all student code/task submissions through the scheduler to dedicated pools

CREATE TABLE IF NOT EXISTS execution_jobs (
    job_id BIGINT AUTO_INCREMENT PRIMARY KEY,

    idempotency_key VARCHAR(512),
    assessment_id BIGINT NOT NULL,
    attempt_id BIGINT,
    submission_id BIGINT,
    question_id BIGINT,
    student_id INT NOT NULL,

    assessment_kind VARCHAR(30) NOT NULL,
    language_runtime VARCHAR(50) NOT NULL,
    execution_pool VARCHAR(30) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'QUEUED',
    error_category VARCHAR(30),
    result_status VARCHAR(30),

    source_code LONGTEXT,
    stdin TEXT,
    output LONGTEXT,
    error TEXT,
    cpu_time VARCHAR(50),
    memory VARCHAR(50),
    wall_time_ms BIGINT,
    resource_limits TEXT,

    worker_id VARCHAR(128),
    retry_count INT NOT NULL DEFAULT 0,
    max_retries INT NOT NULL DEFAULT 2,
    is_final_submission BOOLEAN NOT NULL DEFAULT FALSE,

    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    started_at DATETIME,
    completed_at DATETIME,

    -- Idempotency: one execution per (assessment, attempt, question, code-hash)
    UNIQUE KEY uq_ej_idempotency (idempotency_key),

    INDEX idx_ej_assessment (assessment_id),
    INDEX idx_ej_attempt (attempt_id),
    INDEX idx_ej_submission (submission_id),
    INDEX idx_ej_student (student_id),
    INDEX idx_ej_status (status),
    INDEX idx_ej_pool (execution_pool),
    INDEX idx_ej_status_pool (status, execution_pool),
    INDEX idx_ej_created (created_at),

    CONSTRAINT fk_ej_assessment FOREIGN KEY (assessment_id) REFERENCES assessments(assessment_id) ON DELETE CASCADE,
    CONSTRAINT fk_ej_attempt FOREIGN KEY (attempt_id) REFERENCES assessment_attempts(attempt_id) ON DELETE SET NULL,
    CONSTRAINT fk_ej_submission FOREIGN KEY (submission_id) REFERENCES assessment_submissions(submission_id) ON DELETE SET NULL,
    CONSTRAINT fk_ej_question FOREIGN KEY (question_id) REFERENCES assessment_questions(question_id) ON DELETE SET NULL,
    CONSTRAINT fk_ej_student FOREIGN KEY (student_id) REFERENCES users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
