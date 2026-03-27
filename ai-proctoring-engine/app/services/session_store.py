"""
In-memory session store.

``SessionStore`` wraps the plain ``dict`` that was previously a raw
module-level variable in ``app.py``.  It provides a typed interface and
encapsulates capacity enforcement.
"""
import logging
from datetime import datetime, timezone
from typing import Dict, Optional

import config

logger = logging.getLogger(__name__)


class SessionStore:
    """Thread-safe-ish in-memory store for active proctoring session metadata.

    Each entry holds the mutable state tracked per session:
    ``studentId``, ``assessmentId``, ``startedAt``, ``frameCount``, and
    a running ``violations`` list.
    """

    def __init__(self, max_sessions: int = config.MAX_SESSIONS) -> None:
        self._max_sessions = max_sessions
        self._sessions: Dict[str, dict] = {}

    # ── Lifecycle ─────────────────────────────────────────────────

    def create(self, session_id: str, student_id: str, assessment_id: str) -> dict:
        """Register a new session.  Raises ``ValueError`` when at capacity."""
        if len(self._sessions) >= self._max_sessions:
            raise ValueError(
                f"Session capacity reached ({self._max_sessions} active sessions)."
            )
        entry = {
            "studentId": student_id,
            "assessmentId": assessment_id,
            "startedAt": datetime.now(timezone.utc).isoformat(),
            "frameCount": 0,
            "violations": [],
        }
        self._sessions[session_id] = entry
        logger.info("Session created: id=%s student=%s", session_id, student_id)
        return entry

    def remove(self, session_id: str) -> bool:
        """Remove *session_id*.  Returns ``True`` when the session existed."""
        existed = session_id in self._sessions
        self._sessions.pop(session_id, None)
        if existed:
            logger.info("Session removed: id=%s", session_id)
        return existed

    # ── Queries ───────────────────────────────────────────────────

    def get(self, session_id: str) -> Optional[dict]:
        return self._sessions.get(session_id)

    def exists(self, session_id: str) -> bool:
        return session_id in self._sessions

    def count(self) -> int:
        return len(self._sessions)

    # ── Mutation helpers ──────────────────────────────────────────

    def increment_frame(self, session_id: str) -> int:
        """Increment the frame counter and return the new count."""
        meta = self._sessions[session_id]
        meta["frameCount"] += 1
        return meta["frameCount"]

    def record_violation(self, session_id: str, violation: dict) -> None:
        self._sessions[session_id]["violations"].append(violation)


# Application-level singleton – imported directly by routes and WS handlers
session_store = SessionStore()
