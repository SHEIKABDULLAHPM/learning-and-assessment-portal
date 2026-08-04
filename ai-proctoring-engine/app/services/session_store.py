"""
In-memory session store.

``SessionStore`` wraps the plain ``dict`` that was previously a raw
module-level variable in ``app.py``. It provides a typed interface and
encapsulates capacity enforcement.
"""
import base64
import logging
import threading
from datetime import datetime, timezone
from typing import Dict, Optional

import config

logger = logging.getLogger(__name__)


def _shrink_frame(image_data: str) -> str:
    """Return a downscaled JPEG of *image_data* (base64) so retaining the latest
    frame doesn't hold ~4.5MB per session in memory. Falls back to the original
    unchanged if the payload isn't decodable as an image."""
    try:
        import cv2
        import numpy as np

        raw = base64.b64decode(image_data)
        arr = np.frombuffer(raw, dtype=np.uint8)
        img = cv2.imdecode(arr, cv2.IMREAD_COLOR)
        if img is None:
            return image_data
        h, w = img.shape[:2]
        max_w = config.MAX_LATEST_FRAME_WIDTH
        if w > max_w:
            scale = max_w / float(w)
            img = cv2.resize(img, (max_w, max(1, int(h * scale))), interpolation=cv2.INTER_AREA)
        ok, jpg = cv2.imencode(".jpg", img, [cv2.IMWRITE_JPEG_QUALITY, 80])
        if not ok:
            return image_data
        return base64.b64encode(jpg.tobytes()).decode("utf-8")
    except Exception:
        return image_data


class SessionStore:
    """Thread-safe in-memory store for active proctoring session metadata."""

    def __init__(self, max_sessions: int = config.MAX_SESSIONS,
                 ttl_seconds: int = config.SESSION_TTL_SECONDS) -> None:
        self._max_sessions = max_sessions
        self._ttl_seconds = ttl_seconds
        self._sessions: Dict[str, dict] = {}
        self._lock = threading.RLock()

    def _is_expired(self, entry: dict, now) -> bool:
        last = entry.get("lastActivityAt")
        if not last:
            return False
        try:
            age = (now - last).total_seconds()
        except Exception:
            return False
        return age > self._ttl_seconds

    def _evict_expired(self, now) -> None:
        for sid in [sid for sid, e in self._sessions.items() if self._is_expired(e, now)]:
            logger.info("Evicting idle session: %s", sid)
            self._sessions.pop(sid, None)

    def create(self, session_id: str, student_id: str, assessment_id: str) -> dict:
        now = datetime.now(timezone.utc)
        with self._lock:
            self._evict_expired(now)
            if session_id in self._sessions:
                raise ValueError("Session already active")
            if len(self._sessions) >= self._max_sessions:
                raise ValueError(
                    f"Session capacity reached ({self._max_sessions} active sessions)."
                )
            entry = {
                "studentId": student_id,
                "assessmentId": assessment_id,
                "startedAt": now.isoformat(),
                "last_activity": now,
                "frameCount": 0,
                "violations": [],
                "latestFrame": None,
            }
            self._sessions[session_id] = entry
        logger.info("Session created: id=%s student=%s", session_id, student_id)
        return entry

    def remove(self, session_id: str) -> bool:
        now = datetime.now(timezone.utc)
        with self._lock:
            existed = session_id in self._sessions
            self._sessions.pop(session_id, None)
        if existed:
            logger.info("Session removed: id=%s", session_id)
        return existed

    def get(self, session_id: str) -> Optional[dict]:
        now = datetime.now(timezone.utc)
        with self._lock:
            self._evict_expired(now)
            return self._sessions.get(session_id)

    def exists(self, session_id: str) -> bool:
        with self._lock:
            self._evict_expired(datetime.now(timezone.utc))
            return session_id in self._sessions

    def count(self) -> int:
        with self._lock:
            self._evict_expired(datetime.now(timezone.utc))
            return len(self._sessions)

    def increment_frame(self, session_id: str) -> int:
        with self._lock:
            meta = self._sessions.get(session_id)
            if meta is None:
                raise KeyError(session_id)
            meta["frameCount"] += 1
            meta["last_activity"] = datetime.now(timezone.utc)
            return meta["frameCount"]

    def update_latest_frame(self, session_id: str, image_data: str) -> None:
        with self._lock:
            meta = self._sessions.get(session_id)
            if meta is None:
                return
            meta["latestFrame"] = _shrink_frame(image_data)
            meta["last_activity"] = datetime.now(timezone.utc)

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
            meta["last_activity"] = datetime.now(timezone.utc)

    def set_reference_embedding(self, session_id: str, embedding: list) -> None:
        with self._lock:
            meta = self._sessions.get(session_id)
            if meta is None:
                return
            meta["referenceEmbedding"] = embedding
            meta["last_activity"] = datetime.now(timezone.utc)

    def set_registration_embedding(self, session_id: str, embedding: list) -> None:
        with self._lock:
            meta = self._sessions.get(session_id)
            if meta is None:
                return
            meta["registrationEmbedding"] = embedding
            meta["last_activity"] = datetime.now(timezone.utc)

    def set_profile_embedding(self, session_id: str, embedding: list) -> None:
        with self._lock:
            meta = self._sessions.get(session_id)
            if meta is None:
                return
            meta["profileEmbedding"] = embedding
            meta["last_activity"] = datetime.now(timezone.utc)

    def get_profile_embedding(self, session_id: str) -> Optional[list]:
        with self._lock:
            meta = self._sessions.get(session_id)
            if meta is None:
                return None
            return meta.get("profileEmbedding")

    def set_identity_status(self, session_id: str, verified: bool, confidence: float) -> None:
        with self._lock:
            meta = self._sessions.get(session_id)
            if meta is None:
                return
            meta["identityVerified"] = bool(verified)
            meta["identityConfidence"] = float(confidence)
            meta["last_activity"] = datetime.now(timezone.utc)


session_store = SessionStore()
