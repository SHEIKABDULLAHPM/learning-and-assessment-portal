-- V096: OBE question tagging, assessment blueprint, and immutable OBE snapshot
-- (additive, idempotent).
--
-- This migration is DATA-MODEL ONLY. It does not modify existing assessment,
-- question, submission, or result rows, and it does not change the role model
-- or permissions. Every table is optional: a paper without tags or without an
-- ACTIVE blueprint keeps the exact legacy behaviour.
--
-- Tables:
--   * question_learning_objectives  - question-to-objective tags (Phase 5)
--   * assessment_blueprints         - versioned blueprint header (Phase 6)
--   * assessment_blueprint_rows     - blueprint target rows (Phase 6)
--   * assessment_obe_snapshots      - immutable frozen OBE data per attempt (Phase 7)
--
-- Idempotent: safe to re-run. Mirrored by guards in SchemaMigrationConfig
-- because ddl-auto=validate runs BEFORE the guard chain.

CREATE TABLE IF NOT EXISTS question_learning_objectives (
    mapping_id BIGINT NOT NULL AUTO_INCREMENT,
    question_id BIGINT NOT NULL,
    objective_id BIGINT NOT NULL,
    created_at DATETIME(6) NULL,
    PRIMARY KEY (mapping_id),
    UNIQUE KEY uq_question_objective (question_id, objective_id),
    KEY idx_question_objectives_objective (objective_id),
    CONSTRAINT fk_question_objective_question FOREIGN KEY (question_id)
        REFERENCES assessment_questions (question_id) ON DELETE CASCADE,
    CONSTRAINT fk_question_objective_objective FOREIGN KEY (objective_id)
        REFERENCES learning_objectives (objective_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS assessment_blueprints (
    blueprint_id BIGINT NOT NULL AUTO_INCREMENT,
    assessment_id BIGINT NOT NULL,
    version INT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    notes TEXT NULL,
    created_by INT NULL,
    created_at DATETIME(6) NULL,
    updated_at DATETIME(6) NULL,
    activated_at DATETIME(6) NULL,
    PRIMARY KEY (blueprint_id),
    UNIQUE KEY uq_blueprint_assessment_version (assessment_id, version),
    KEY idx_blueprints_assessment_status (assessment_id, status),
    CONSTRAINT fk_blueprint_assessment FOREIGN KEY (assessment_id)
        REFERENCES assessments (assessment_id) ON DELETE CASCADE,
    CONSTRAINT fk_blueprint_created_by FOREIGN KEY (created_by)
        REFERENCES users (user_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS assessment_blueprint_rows (
    row_id BIGINT NOT NULL AUTO_INCREMENT,
    blueprint_id BIGINT NOT NULL,
    dimension VARCHAR(20) NOT NULL,
    ref_id BIGINT NULL,
    ref_key VARCHAR(120) NOT NULL,
    label VARCHAR(255) NULL,
    target_count INT NULL,
    target_percentage DECIMAL(5,2) NULL,
    min_count INT NULL,
    max_count INT NULL,
    display_order INT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NULL,
    PRIMARY KEY (row_id),
    UNIQUE KEY uq_blueprint_row_dimension (blueprint_id, dimension, ref_key),
    KEY idx_blueprint_rows_blueprint (blueprint_id),
    CONSTRAINT fk_blueprint_row_blueprint FOREIGN KEY (blueprint_id)
        REFERENCES assessment_blueprints (blueprint_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS assessment_obe_snapshots (
    snapshot_id BIGINT NOT NULL AUTO_INCREMENT,
    assessment_id BIGINT NOT NULL,
    attempt_id BIGINT NULL,
    result_id BIGINT NULL,
    blueprint_id BIGINT NULL,
    snapshot_version INT NOT NULL DEFAULT 1,
    obe_json LONGTEXT NOT NULL,
    captured_at DATETIME(6) NULL,
    PRIMARY KEY (snapshot_id),
    UNIQUE KEY uq_obe_snapshot_attempt (attempt_id),
    KEY idx_obe_snapshots_assessment (assessment_id),
    KEY idx_obe_snapshots_result (result_id),
    CONSTRAINT fk_obe_snapshot_assessment FOREIGN KEY (assessment_id)
        REFERENCES assessments (assessment_id) ON DELETE CASCADE,
    CONSTRAINT fk_obe_snapshot_attempt FOREIGN KEY (attempt_id)
        REFERENCES assessment_attempts (attempt_id) ON DELETE CASCADE,
    CONSTRAINT fk_obe_snapshot_result FOREIGN KEY (result_id)
        REFERENCES assessment_results (result_id) ON DELETE SET NULL,
    CONSTRAINT fk_obe_snapshot_blueprint FOREIGN KEY (blueprint_id)
        REFERENCES assessment_blueprints (blueprint_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
