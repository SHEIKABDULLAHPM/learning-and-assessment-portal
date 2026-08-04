-- V017: Replace the OTP-based password reset with secure single-use reset links.
--
-- Backs the email reset-link "forgot password" flow: a high-entropy token
-- (32 random bytes, hex-encoded) is issued on request, stored here as a SHA-256
-- hash, and matched + marked used on reset. `used` makes each link single-use
-- and `expires_at` makes it time-limited. The legacy `password_reset_otps`
-- table is dropped — the OTP system is fully removed.
--
-- Run manually:
--   mysql -u root -p learning_assessment_portal < sql/migrations/V017__password_reset_tokens.sql

CREATE TABLE IF NOT EXISTS password_reset_tokens (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    email      VARCHAR(255) NOT NULL,
    token_hash VARCHAR(128) NOT NULL,
    expires_at DATETIME     NOT NULL,
    used       TINYINT(1)   NOT NULL DEFAULT 0,
    created_at DATETIME     NOT NULL
);

CREATE INDEX idx_password_reset_tokens_email ON password_reset_tokens (email);
CREATE INDEX idx_password_reset_tokens_token_hash ON password_reset_tokens (token_hash);
CREATE INDEX idx_password_reset_tokens_expires ON password_reset_tokens (expires_at);

DROP TABLE IF EXISTS password_reset_otps;
