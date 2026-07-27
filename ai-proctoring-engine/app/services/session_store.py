"""
In-memory session store.

``SessionStore`` wraps the plain ``dict`` that was previously a raw
module-level variable in ``app.py``. It provides a typed interface and
encapsulates capacity enforcement.
"""
import logging
import threading
from datetime import datetime, timezone
from typing import Dict, Optional

import config

logger = logging.getLogger(__name__)


class SessionStore:
    """Thread-safe in-memory store for active proctoring session metadata."""

    def __init__(self, max_sessions: int = config.MAX_SESSIONS) -> None:
        self._max_sessions = max_sessions
        self._sessions: Dict[str, dict] = {}
        self._lock = threading.RLock()

    def create(self, session_id: str, student_id: str, assessment_id: str) -> dict:
        with self._lock:
            if session_id in self._sessions:
                raise ValueError("Session already active")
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
                "latestFrame": None,
            }
            self._sessions[session_id] = entry
        logger.info("Session created: id=%s student=%s", session_id, student_id)
        return entry

    def remove(self, session_id: str) -> bool:
        with self._lock:
            existed = session_id in self._sessions
            self._sessions.pop(session_id, None)
        if existed:
            logger.info("Session removed: id=%s", session_id)
        return existed

    def get(self, session_id: str) -> Optional[dict]:
        with self._lock:
            return self._sessions.get(session_id)

    def exists(self, session_id: str) -> bool:
        with self._lock:
            return session_id in self._sessions

    def count(self) -> int:
        with self._lock:
            return len(self._sessions)

    def increment_frame(self, session_id: str) -> int:
        with self._lock:
            meta = self._sessions.get(session_id)
            if meta is None:
                raise KeyError(session_id)
            meta["frameCount"] += 1
            return meta["frameCount"]

    def update_latest_frame(self, session_id: str, image_data: str) -> None:
        with self._lock:
            meta = self._sessions.get(session_id)
            if meta is None:
                return
            meta["latestFrame"] = image_data

    def get_latest_frame(self, session_id: str) -> Optional[str]:
        with self._lock:
            meta = self._sessions.get(session_id)
            if meta is None:
                return None
            return meta.get("latestFrame")

    def record_violation(self, session_id: str, violation: dict) -> None:
        with self._lock:
            meta = self._sessions.get(session_id)
            if meta is None:
                return
            violations = meta["violations"]
            violations.append(violation)
            if len(violations) > config.MAX_VIOLATIONS_PER_SESSION:
                del violations[:-config.MAX_VIOLATIONS_PER_SESSION]

    def set_reference_embedding(self, session_id: str, embedding: list) -> None:
        with self._lock:
            meta = self._sessions.get(session_id)
            if meta is None:
                return
            meta["referenceEmbedding"] = embedding


session_store = SessionStore()
