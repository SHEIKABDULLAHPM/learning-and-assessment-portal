-- Add per-user single-session epoch persisted for cross-instance enforcement.
-- ActiveSessionRegistry stores the current session epoch here so all backend
-- instances agree on which access tokens are valid (an in-memory registry made
-- tokens minted on one instance look stale on another under load balancing,
-- randomly logging students out). NULL = no session minted yet (enforcement
-- suspended for that user). Applied automatically by SchemaMigrationConfig at
-- startup if missing.
ALTER TABLE users ADD COLUMN session_epoch BIGINT NULL;
