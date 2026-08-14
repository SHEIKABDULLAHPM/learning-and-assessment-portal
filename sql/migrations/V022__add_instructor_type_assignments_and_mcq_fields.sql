-- V022: Instructor category & type assignments and MCQ question fields

CREATE TABLE IF NOT EXISTS instructor_type_assignments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    type_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (user_id) REFERENCES Users(user_id) ON DELETE CASCADE,
    FOREIGN KEY (type_id) REFERENCES assessment_types(type_id) ON DELETE CASCADE,
    UNIQUE KEY uk_user_type (user_id, type_id)
);

ALTER TABLE assessment_questions
    ADD COLUMN options_json TEXT NULL,
    ADD COLUMN correct_answer VARCHAR(255) NULL;
