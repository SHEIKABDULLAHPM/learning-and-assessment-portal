-- V092: Widen proctoring_sessions status enum to support production-grade lifecycle states:
-- INTERRUPTED (temporary connection loss / in recovery grace period)
-- EXPIRED (slot / attempt duration elapsed)
-- ABANDONED (idle during setup or never returned after grace period)

ALTER TABLE proctoring_sessions
  MODIFY COLUMN status ENUM(
    'APPROVED',
    'COMPLETED',
    'ENDED',
    'INVALIDATED',
    'IN_PROGRESS',
    'RECONNECTED',
    'REJECTED',
    'TERMINATED',
    'INTERRUPTED',
    'EXPIRED',
    'ABANDONED'
  ) NOT NULL DEFAULT 'APPROVED';

