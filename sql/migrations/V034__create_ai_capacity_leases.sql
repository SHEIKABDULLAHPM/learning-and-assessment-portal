-- V034: AI proctoring capacity leases.
--
-- The AI engine enforces a hard MAX_SESSIONS=20 budget (503 SESSION_CAPACITY_REACHED
-- beyond it) and, until this migration, the backend never called stop_proctoring on
-- terminal paths, so engine capacity could leak until TTL eviction. This table is the
-- backend's authoritative admission record: one lease per student who holds a slot,
-- acquired at exam start (registerFace) via an atomic INSERT-OR-REJECT, released on
-- every terminal path, and reconciled by a periodic sweep so abandoned/expired leases
-- can never permanently consume capacity.

CREATE TABLE IF NOT EXISTS ai_capacity_leases (
    id BIGINT NOT NULL AUTO_INCREMENT,
    student_id INT NOT NULL,
    session_id VARCHAR(64) NOT NULL,
    assessment_id BIGINT NOT NULL,
    acquired_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_activity_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at DATETIME NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_ai_capacity_session (session_id),
    UNIQUE KEY uq_ai_capacity_student (student_id),
    KEY idx_ai_capacity_assessment (assessment_id),
    KEY idx_ai_capacity_expiry (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;