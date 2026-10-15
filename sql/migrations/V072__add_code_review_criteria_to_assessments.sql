-- V072: Add Code Review Criteria columns to assessments
ALTER TABLE assessments
ADD COLUMN IF NOT EXISTS code_review_criteria_enabled BOOLEAN NOT NULL DEFAULT FALSE,
ADD COLUMN IF NOT EXISTS code_review_min_percentage DOUBLE NULL,
ADD COLUMN IF NOT EXISTS code_review_max_percentage DOUBLE NULL,
ADD COLUMN IF NOT EXISTS code_review_require_all_tests BOOLEAN NOT NULL DEFAULT TRUE,
ADD COLUMN IF NOT EXISTS code_review_require_clean_code BOOLEAN NOT NULL DEFAULT FALSE,
ADD COLUMN IF NOT EXISTS code_review_criteria_rules TEXT NULL;
