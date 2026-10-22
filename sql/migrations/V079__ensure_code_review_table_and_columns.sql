-- V073: Ensure code_reviews and code_review_messages tables and columns exist
CREATE TABLE IF NOT EXISTS code_reviews (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    student_id INT NOT NULL,
    instructor_id INT NULL,
    course_id INT NULL,
    assessment_id BIGINT NULL,
    result_id BIGINT NULL,
    title VARCHAR(255) NOT NULL,
    code_snippet LONGTEXT NOT NULL,
    language VARCHAR(50) NOT NULL DEFAULT 'java',
    reason LONGTEXT NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'OPEN',
    test_score DOUBLE NULL,
    test_max_score DOUBLE NULL,
    test_percentage DOUBLE NULL,
    test_passed BOOLEAN NULL,
    instructor_comments LONGTEXT NULL,
    instructor_solution LONGTEXT NULL,
    slot_timing VARCHAR(100) NULL,
    course_name_with_level VARCHAR(255) NULL,
    question_id BIGINT NULL,
    question_number INT NULL,
    question_title VARCHAR(255) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_cr_student FOREIGN KEY (student_id) REFERENCES Users(user_id) ON DELETE CASCADE,
    CONSTRAINT fk_cr_instructor FOREIGN KEY (instructor_id) REFERENCES Users(user_id) ON DELETE SET NULL,
    CONSTRAINT fk_cr_course FOREIGN KEY (course_id) REFERENCES courses(course_id) ON DELETE SET NULL,
    CONSTRAINT fk_cr_assessment FOREIGN KEY (assessment_id) REFERENCES assessments(assessment_id) ON DELETE SET NULL,
    CONSTRAINT fk_cr_result FOREIGN KEY (result_id) REFERENCES assessment_results(result_id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS code_review_messages (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    review_id BIGINT NOT NULL,
    sender_id INT NOT NULL,
    message LONGTEXT NOT NULL,
    code_snippet LONGTEXT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_crm_review FOREIGN KEY (review_id) REFERENCES code_reviews(id) ON DELETE CASCADE,
    CONSTRAINT fk_crm_sender FOREIGN KEY (sender_id) REFERENCES Users(user_id) ON DELETE CASCADE
);
