-- V016: Add password reset OTP storage table.
--
-- Backs the email-OTP "forgot password" flow: an OTP is hashed (SHA-256) and
-- stored here on request, then matched + marked used on reset. `attempt_count`
-- limits brute-force guesses; `used` makes each code single-use.
--
-- Run manually:
--   mysql -u root -p learning_assessment_portal < sql/migrations/V016__add_password_reset_otps.sql

CREATE TABLE IF NOT EXISTS password_reset_otps (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    email         VARCHAR(255) NOT NULL,
    otp_hash      VARCHAR(128) NOT NULL,
    expires_at    DATETIME     NOT NULL,
    used          TINYINT(1)   NOT NULL DEFAULT 0,
    attempt_count INT          NOT NULL DEFAULT 0,
    created_at    DATETIME     NOT NULL
);

CREATE INDEX idx_password_reset_otps_email ON password_reset_otps (email);
CREATE INDEX idx_password_reset_otps_expires ON password_reset_otps (expires_at);