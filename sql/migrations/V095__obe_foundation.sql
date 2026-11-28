-- V095: OBE foundation (additive, idempotent).
--
-- Introduces the academic-outcomes layer used by later phases (question bank tagging,
-- blueprint validation, analytics/attainment). This migration is DATA-MODEL ONLY:
-- it does not modify existing assessment/question/result rows and does not change the
-- role model or permissions.
--
-- Entities:
--   * program_outcomes              - program-level outcomes (POs), admin-managed
--   * bloom_levels                  - reference taxonomy levels, seeded
--   * course_topics                 - course/level topics instructors manage
--   * course_learning_outcomes      - CLOs scoped to a course
--   * clo_po_mappings               - many-to-many CLO <-> PO alignment
--   * learning_objectives           - measurable objectives under a topic/CLO with Bloom
--   * learning_objective_clo_mappings - many-to-many objective <-> CLO alignment
--
-- Idempotent: safe to re-run. Mirrored by guards in SchemaMigrationConfig because
-- ddl-auto=validate runs BEFORE the guard chain.

CREATE TABLE IF NOT EXISTS program_outcomes (
    po_id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(50) NOT NULL,
    title VARCHAR(255) NOT NULL,
    description TEXT NULL,
    active BIT(1) NOT NULL DEFAULT b'1',
    created_at DATETIME(6) NULL,
    updated_at DATETIME(6) NULL,
    PRIMARY KEY (po_id),
    UNIQUE KEY uq_program_outcomes_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS bloom_levels (
    bloom_id BIGINT NOT NULL AUTO_INCREMENT,
    level_order INT NOT NULL,
    code VARCHAR(50) NOT NULL,
    name VARCHAR(100) NOT NULL,
    description TEXT NULL,
    active BIT(1) NOT NULL DEFAULT b'1',
    created_at DATETIME(6) NULL,
    updated_at DATETIME(6) NULL,
    PRIMARY KEY (bloom_id),
    UNIQUE KEY uq_bloom_levels_code (code),
    UNIQUE KEY uq_bloom_levels_order (level_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS course_topics (
    topic_id BIGINT NOT NULL AUTO_INCREMENT,
    course_id INT NOT NULL,
    level_id BIGINT NULL,
    name VARCHAR(255) NOT NULL,
    description TEXT NULL,
    display_order INT NOT NULL DEFAULT 0,
    active BIT(1) NOT NULL DEFAULT b'1',
    created_at DATETIME(6) NULL,
    updated_at DATETIME(6) NULL,
    PRIMARY KEY (topic_id),
    KEY idx_course_topics_course (course_id),
    KEY idx_course_topics_level (level_id),
    CONSTRAINT fk_course_topics_course FOREIGN KEY (course_id)
        REFERENCES courses (course_id) ON DELETE CASCADE,
    CONSTRAINT fk_course_topics_level FOREIGN KEY (level_id)
        REFERENCES course_levels (level_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS course_learning_outcomes (
    clo_id BIGINT NOT NULL AUTO_INCREMENT,
    course_id INT NOT NULL,
    code VARCHAR(50) NOT NULL,
    title VARCHAR(255) NOT NULL,
    description TEXT NULL,
    active BIT(1) NOT NULL DEFAULT b'1',
    created_at DATETIME(6) NULL,
    updated_at DATETIME(6) NULL,
    PRIMARY KEY (clo_id),
    UNIQUE KEY uq_course_clo_code (course_id, code),
    KEY idx_course_clos_course (course_id),
    CONSTRAINT fk_course_clos_course FOREIGN KEY (course_id)
        REFERENCES courses (course_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS clo_po_mappings (
    mapping_id BIGINT NOT NULL AUTO_INCREMENT,
    clo_id BIGINT NOT NULL,
    po_id BIGINT NOT NULL,
    weight DECIMAL(5,2) NULL,
    created_at DATETIME(6) NULL,
    PRIMARY KEY (mapping_id),
    UNIQUE KEY uq_clo_po_mapping (clo_id, po_id),
    KEY idx_clo_po_po (po_id),
    CONSTRAINT fk_clo_po_clo FOREIGN KEY (clo_id)
        REFERENCES course_learning_outcomes (clo_id) ON DELETE CASCADE,
    CONSTRAINT fk_clo_po_po FOREIGN KEY (po_id)
        REFERENCES program_outcomes (po_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS learning_objectives (
    objective_id BIGINT NOT NULL AUTO_INCREMENT,
    course_id INT NOT NULL,
    topic_id BIGINT NULL,
    bloom_id BIGINT NULL,
    code VARCHAR(50) NULL,
    title VARCHAR(255) NOT NULL,
    description TEXT NULL,
    active BIT(1) NOT NULL DEFAULT b'1',
    created_at DATETIME(6) NULL,
    updated_at DATETIME(6) NULL,
    PRIMARY KEY (objective_id),
    KEY idx_learning_objectives_course (course_id),
    KEY idx_learning_objectives_topic (topic_id),
    KEY idx_learning_objectives_bloom (bloom_id),
    CONSTRAINT fk_learning_objectives_course FOREIGN KEY (course_id)
        REFERENCES courses (course_id) ON DELETE CASCADE,
    CONSTRAINT fk_learning_objectives_topic FOREIGN KEY (topic_id)
        REFERENCES course_topics (topic_id) ON DELETE SET NULL,
    CONSTRAINT fk_learning_objectives_bloom FOREIGN KEY (bloom_id)
        REFERENCES bloom_levels (bloom_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS learning_objective_clo_mappings (
    mapping_id BIGINT NOT NULL AUTO_INCREMENT,
    objective_id BIGINT NOT NULL,
    clo_id BIGINT NOT NULL,
    created_at DATETIME(6) NULL,
    PRIMARY KEY (mapping_id),
    UNIQUE KEY uq_objective_clo_mapping (objective_id, clo_id),
    KEY idx_objective_clo_clo (clo_id),
    CONSTRAINT fk_objective_clo_objective FOREIGN KEY (objective_id)
        REFERENCES learning_objectives (objective_id) ON DELETE CASCADE,
    CONSTRAINT fk_objective_clo_clo FOREIGN KEY (clo_id)
        REFERENCES course_learning_outcomes (clo_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Seed Bloom's Revised Taxonomy levels. INSERT IGNORE keeps re-runs idempotent and
-- preserves any admin-edited descriptions/names for existing rows.
INSERT IGNORE INTO bloom_levels (level_order, code, name, description, active, created_at, updated_at) VALUES
    (1, 'REMEMBER',   'Remember',   'Recall facts and basic concepts.',                    b'1', NOW(6), NOW(6)),
    (2, 'UNDERSTAND', 'Understand', 'Explain ideas or concepts.',                           b'1', NOW(6), NOW(6)),
    (3, 'APPLY',      'Apply',      'Use information in new situations.',                   b'1', NOW(6), NOW(6)),
    (4, 'ANALYZE',    'Analyze',    'Draw connections among ideas.',                        b'1', NOW(6), NOW(6)),
    (5, 'EVALUATE',   'Evaluate',   'Justify a stand or decision.',                         b'1', NOW(6), NOW(6)),
    (6, 'CREATE',     'Create',     'Produce new or original work.',                        b'1', NOW(6), NOW(6));
