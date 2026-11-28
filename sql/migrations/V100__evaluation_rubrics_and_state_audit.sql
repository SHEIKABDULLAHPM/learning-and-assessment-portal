-- V100: State transition history, descriptive rubric evaluation, and result correction audits (additive, idempotent).

CREATE TABLE IF NOT EXISTS assessment_state_transitions (
    transition_id BIGINT NOT NULL AUTO_INCREMENT,
    entity_type VARCHAR(30) NOT NULL,
    entity_id BIGINT NOT NULL,
    from_status VARCHAR(40) NULL,
    to_status VARCHAR(40) NOT NULL,
    actor_id INT NULL,
    reason TEXT NULL,
    created_at DATETIME(6) NULL,
    PRIMARY KEY (transition_id),
    KEY idx_ast_entity (entity_type, entity_id),
    CONSTRAINT fk_ast_actor FOREIGN KEY (actor_id)
        REFERENCES users (user_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS evaluation_rubric_scores (
    rubric_score_id BIGINT NOT NULL AUTO_INCREMENT,
    attempt_id BIGINT NOT NULL,
    question_id BIGINT NOT NULL,
    awarded_marks DOUBLE NOT NULL,
    max_marks DOUBLE NOT NULL,
    feedback TEXT NULL,
    criteria_breakdown_json LONGTEXT NULL,
    graded_by INT NULL,
    graded_at DATETIME(6) NULL,
    PRIMARY KEY (rubric_score_id),
    UNIQUE KEY uq_rubric_attempt_question (attempt_id, question_id),
    KEY idx_rubric_attempt (attempt_id),
    CONSTRAINT fk_rubric_attempt FOREIGN KEY (attempt_id)
        REFERENCES assessment_attempts (attempt_id) ON DELETE CASCADE,
    CONSTRAINT fk_rubric_question FOREIGN KEY (question_id)
        REFERENCES assessment_questions (question_id) ON DELETE CASCADE,
    CONSTRAINT fk_rubric_graded_by FOREIGN KEY (graded_by)
        REFERENCES users (user_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS result_correction_audits (
    correction_id BIGINT NOT NULL AUTO_INCREMENT,
    result_id BIGINT NOT NULL,
    actor_id INT NULL,
    reason TEXT NOT NULL,
    previous_value VARCHAR(255) NOT NULL,
    updated_value VARCHAR(255) NOT NULL,
    created_at DATETIME(6) NULL,
    PRIMARY KEY (correction_id),
    KEY idx_rca_result (result_id),
    CONSTRAINT fk_rca_result FOREIGN KEY (result_id)
        REFERENCES assessment_results (result_id) ON DELETE CASCADE,
    CONSTRAINT fk_rca_actor FOREIGN KEY (actor_id)
        REFERENCES users (user_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

