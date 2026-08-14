-- Assessment Categories and Types Migration
-- V020__add_assessment_categories_and_types.sql

-- Create assessment_categories table
CREATE TABLE assessment_categories (
    category_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    description TEXT,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    display_order INT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)
);

-- Create assessment_types table
CREATE TABLE assessment_types (
    type_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    category_id BIGINT NOT NULL,
    name VARCHAR(100) NOT NULL,
    description TEXT,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    display_order INT NOT NULL DEFAULT 0,
    config_json TEXT,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    FOREIGN KEY (category_id) REFERENCES assessment_categories(category_id) ON DELETE CASCADE,
    UNIQUE KEY uk_category_type_name (category_id, name)
);

-- Add category_id, type_id, and allowed_compilers columns to assessments table
ALTER TABLE assessments
    ADD COLUMN category_id BIGINT NULL,
    ADD COLUMN type_id BIGINT NULL,
    ADD COLUMN allowed_compilers TEXT NULL;

-- Add foreign key constraints
ALTER TABLE assessments
    ADD CONSTRAINT fk_assessment_category
    FOREIGN KEY (category_id) REFERENCES assessment_categories(category_id) ON DELETE SET NULL;

ALTER TABLE assessments
    ADD CONSTRAINT fk_assessment_type
    FOREIGN KEY (type_id) REFERENCES assessment_types(type_id) ON DELETE SET NULL;

-- Add indexes for better query performance
CREATE INDEX idx_assessments_category ON assessments(category_id);
CREATE INDEX idx_assessments_type ON assessments(type_id);

-- Insert default categories
INSERT INTO assessment_categories (name, description, enabled, display_order, created_at, updated_at) VALUES
('Coding', 'Programming and coding assessments', TRUE, 1, NOW(), NOW()),
('MCQ', 'Multiple choice question assessments', TRUE, 2, NOW(), NOW()),
('Linux', 'Linux command line and system administration assessments', TRUE, 3, NOW(), NOW()),
('Other', 'Other assessment categories', TRUE, 4, NOW(), NOW());

-- Insert default types for Coding category
INSERT INTO assessment_types (category_id, name, description, enabled, display_order, created_at, updated_at) VALUES
((SELECT category_id FROM assessment_categories WHERE name = 'Coding'), 'C', 'C programming language', TRUE, 1, NOW(), NOW()),
((SELECT category_id FROM assessment_categories WHERE name = 'Coding'), 'C++', 'C++ programming language', TRUE, 2, NOW(), NOW()),
((SELECT category_id FROM assessment_categories WHERE name = 'Coding'), 'Java', 'Java programming language', TRUE, 3, NOW(), NOW()),
((SELECT category_id FROM assessment_categories WHERE name = 'Coding'), 'Python', 'Python programming language', TRUE, 4, NOW(), NOW()),
((SELECT category_id FROM assessment_categories WHERE name = 'Coding'), 'JavaScript', 'JavaScript programming language', TRUE, 5, NOW(), NOW());

-- Insert default types for MCQ category
INSERT INTO assessment_types (category_id, name, description, enabled, display_order, created_at, updated_at) VALUES
((SELECT category_id FROM assessment_categories WHERE name = 'MCQ'), 'Standard MCQ', 'Standard multiple choice questions', TRUE, 1, NOW(), NOW()),
((SELECT category_id FROM assessment_categories WHERE name = 'MCQ'), 'Multiple Answer', 'Multiple correct answers per question', TRUE, 2, NOW(), NOW());

-- Insert default types for Linux category
INSERT INTO assessment_types (category_id, name, description, enabled, display_order, created_at, updated_at) VALUES
((SELECT category_id FROM assessment_categories WHERE name = 'Linux'), 'Command Line', 'Linux command line proficiency', TRUE, 1, NOW(), NOW()),
((SELECT category_id FROM assessment_categories WHERE name = 'Linux'), 'System Administration', 'Linux system administration tasks', TRUE, 2, NOW(), NOW());