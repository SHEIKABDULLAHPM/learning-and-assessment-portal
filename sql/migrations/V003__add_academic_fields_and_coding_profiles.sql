-- V003: Add academic fields to Users and create coding_profiles table

ALTER TABLE Users
    ADD COLUMN roll_number VARCHAR(50) DEFAULT NULL,
    ADD COLUMN employee_id VARCHAR(50) DEFAULT NULL,
    ADD COLUMN program VARCHAR(100) DEFAULT NULL,
    ADD COLUMN year VARCHAR(20) DEFAULT NULL,
    ADD COLUMN semester VARCHAR(20) DEFAULT NULL,
    ADD COLUMN designation VARCHAR(100) DEFAULT NULL;

CREATE TABLE IF NOT EXISTS coding_profiles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL UNIQUE,
    leetcode_username VARCHAR(100) DEFAULT NULL,
    leetcode_rating VARCHAR(20) DEFAULT NULL,
    leetcode_global_rank VARCHAR(20) DEFAULT NULL,
    leetcode_problems_solved INT DEFAULT 0,
    leetcode_easy_solved INT DEFAULT 0,
    leetcode_total_submissions INT DEFAULT 0,
    leetcode_contest_history TEXT DEFAULT NULL,
    leetcode_medium_solved INT DEFAULT 0,
    leetcode_hard_solved INT DEFAULT 0,
    leetcode_contest_rating VARCHAR(20) DEFAULT NULL,
    leetcode_raw_json TEXT DEFAULT NULL,
    leetcode_last_fetched DATETIME DEFAULT NULL,
    github_username VARCHAR(100) DEFAULT NULL,
    github_languages TEXT DEFAULT NULL,
    github_recent_activity TEXT DEFAULT NULL,
    github_public_repos INT DEFAULT 0,
    github_followers INT DEFAULT 0,
    github_following INT DEFAULT 0,
    github_contributions INT DEFAULT 0,
    github_pinned_repos TEXT DEFAULT NULL,
    github_raw_json TEXT DEFAULT NULL,
    github_last_fetched DATETIME DEFAULT NULL,
    linkedin_url VARCHAR(500) DEFAULT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_coding_profile_user FOREIGN KEY (user_id) REFERENCES Users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
