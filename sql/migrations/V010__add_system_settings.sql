-- Create system_settings table for feature toggles
CREATE TABLE IF NOT EXISTS system_settings (
    id INT NOT NULL AUTO_INCREMENT,
    enable_self_registration TINYINT(1) NOT NULL DEFAULT 1,
    enable_google_auth TINYINT(1) NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Ensure the singleton row exists
INSERT INTO system_settings (id, enable_self_registration, enable_google_auth)
VALUES (1, 1, 0)
ON DUPLICATE KEY UPDATE id = id;
