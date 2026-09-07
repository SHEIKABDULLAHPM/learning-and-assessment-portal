-- V056: Assessment Sections — first-class entity for multi-section assessments.
-- One assessment can contain multiple sections, each with its own category/type/order.
-- This replaces the legacy section_name string field on assessment_questions.

CREATE TABLE IF NOT EXISTS assessment_sections (
    section_id BIGINT NOT NULL AUTO_INCREMENT,
    assessment_id BIGINT NOT NULL,
    title VARCHAR(200) NOT NULL,
    description TEXT NULL,
    category_id BIGINT NULL,
    type_id BIGINT NULL,
    display_order INT NOT NULL DEFAULT 1,
    navigation_mode VARCHAR(20) NOT NULL DEFAULT 'FREE',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NULL,
    PRIMARY KEY (section_id),
    UNIQUE KEY uq_section_assessment_order (assessment_id, display_order),
    KEY idx_section_assessment (assessment_id),
    KEY idx_section_category (category_id),
    KEY idx_section_type (type_id),
    CONSTRAINT fk_section_assessment FOREIGN KEY (assessment_id) REFERENCES assessments(assessment_id) ON DELETE CASCADE,
    CONSTRAINT fk_section_category FOREIGN KEY (category_id) REFERENCES assessment_categories(category_id) ON DELETE SET NULL,
    CONSTRAINT fk_section_type FOREIGN KEY (type_id) REFERENCES assessment_types(type_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Add section_id FK to assessment_questions (nullable for backward compat with existing questions)
SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_questions' AND COLUMN_NAME = 'section_id');
SET @sql = IF(@col = 0,
    'ALTER TABLE assessment_questions ADD COLUMN section_id BIGINT NULL',
    'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx = (SELECT COUNT(*) FROM information_schema.STATISTICS
           WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_questions' AND INDEX_NAME = 'idx_aq_section');
SET @sql2 = IF(@idx = 0,
    'CREATE INDEX idx_aq_section ON assessment_questions (section_id)',
    'SELECT 1');
PREPARE stmt2 FROM @sql2; EXECUTE stmt2; DEALLOCATE PREPARE stmt2;

SET @fk = (SELECT COUNT(*) FROM information_schema.TABLE_CONSTRAINTS
           WHERE CONSTRAINT_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_questions'
           AND CONSTRAINT_NAME = 'fk_aq_section');
SET @sql3 = IF(@fk = 0,
    'ALTER TABLE assessment_questions ADD CONSTRAINT fk_aq_section FOREIGN KEY (section_id) REFERENCES assessment_sections(section_id) ON DELETE SET NULL',
    'SELECT 1');
PREPARE stmt3 FROM @sql3; EXECUTE stmt3; DEALLOCATE PREPARE stmt3;

-- Auto-create one default section per existing assessment that has questions but no sections.
-- This preserves backward compatibility: existing single-section assessments get a default section.
-- The section inherits the assessment's category/type if set.
INSERT IGNORE INTO assessment_sections (assessment_id, title, display_order, category_id, type_id, navigation_mode, enabled)
SELECT a.assessment_id,
       COALESCE(a.category_id, 'Default Section'),
       1,
       a.category_id,
       a.type_id,
       'FREE',
       TRUE
FROM assessments a
WHERE EXISTS (SELECT 1 FROM assessment_questions q WHERE q.assessment_id = a.assessment_id)
  AND NOT EXISTS (SELECT 1 FROM assessment_sections s WHERE s.assessment_id = a.assessment_id);

-- Migrate existing question section_name to section_id links where possible.
-- For assessments that just got a default section, link all questions to it.
UPDATE assessment_questions q
JOIN assessment_sections s ON s.assessment_id = q.assessment_id AND s.display_order = 1
SET q.section_id = s.section_id
WHERE q.section_id IS NULL;
