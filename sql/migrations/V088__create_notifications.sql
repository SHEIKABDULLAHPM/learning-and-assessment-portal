-- V088: in-app notification inbox (STU-A09).
--
-- A lean, append-only inbox: one row per event addressed to one user. read_at is the
-- only mutable column. Rows cascade with the user so deleting an account cannot leave
-- notifications pointing at a nonexistent recipient.
--
-- Idempotent: safe to re-run. Mirrored by a CREATE TABLE guard in SchemaMigrationConfig
-- because ddl-auto=validate runs BEFORE the guard chain, so a reset DB needs this applied
-- (or the guard to have run) before the backend starts.

CREATE TABLE IF NOT EXISTS notifications (
    notification_id BIGINT NOT NULL AUTO_INCREMENT,
    user_id INT NOT NULL,
    type VARCHAR(40) NOT NULL,
    title VARCHAR(200) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    link VARCHAR(500) NULL,
    read_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (notification_id),
    KEY idx_notifications_user (user_id),
    KEY idx_notifications_unread (user_id, read_at),
    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
