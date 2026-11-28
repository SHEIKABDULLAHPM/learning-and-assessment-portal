-- V089: server-side practice sessions (STU-A10).
--
-- The practice arena's entry gate was `sessionStorage.practice_started` — a browser flag
-- the server could not see, so `POST /practice-problems/{id}/run` and `/submit` accepted
-- work from any authenticated student and the "session" died with a cleared tab. This
-- table is the real state: one open row per student, opened explicitly, expired by the
-- server, closed by the student.
--
-- It carries no scoring meaning (practice is ungraded). Rows cascade with the user, and
-- they are append-only history: ending a session sets status/ended_at, it never deletes.
--
-- Idempotent: safe to re-run. Mirrored by a CREATE TABLE guard in SchemaMigrationConfig
-- because ddl-auto=validate runs BEFORE the guard chain, so a reset DB needs this applied
-- (or the guard to have run) before the backend starts.

CREATE TABLE IF NOT EXISTS practice_sessions (
    session_id BIGINT NOT NULL AUTO_INCREMENT,
    user_id INT NOT NULL,
    status VARCHAR(16) NOT NULL,
    started_at DATETIME NOT NULL,
    last_activity_at DATETIME NULL,
    ended_at DATETIME NULL,
    end_reason VARCHAR(40) NULL,
    PRIMARY KEY (session_id),
    KEY idx_practice_sessions_user_status (user_id, status),
    KEY idx_practice_sessions_started (started_at),
    CONSTRAINT fk_practice_sessions_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
