"""
Shared data models for the proctoring detection pipeline.
"""
from dataclasses import dataclass, field
from typing import Optional

import numpy as np


@dataclass
class DetectionResult:
    """Represents the outcome of a single detection check."""

    violation_type: Optional[str] = None
    confidence: float = 0.0
    severity: str = "MEDIUM"
    details: str = ""
    detected: bool = False


@dataclass
class SessionState:
    """Tracks per-student state that must persist across consecutive frames."""

    eye_closed_frames: int = 0
    look_away_frames: int = 0
    frame_count: int = 0
    no_person_streak: int = 0
    looking_away_events: int = 0
    recent_violation_frames: int = 0
    behavior_cooldown_frames: int = 0
    last_face_location: Optional[tuple] = None
    # Monotonic clock of the last frame processed for this session. Used to
    # TTL-evict analyzer state for sessions whose REST entry was already
    # evicted (or that were stopped without an explicit remove), so the
    # in-process dict cannot grow without bound.
    last_activity: float = field(default_factory=lambda: _now())
    # Embedding of the live webcam frame captured at exam start. This is the
    # person who actually sat down and passed the profile-photo registration.
    registration_embedding: Optional[np.ndarray] = None
    # Embedding of the student's profile photo — the authoritative identity the
    # registered person was matched against. Kept so continuous verification can
    # re-confirm against the real identity, not only the registered capture.
    profile_embedding: Optional[np.ndarray] = None
    # Backward-compatible alias kept for callers that only track one reference.
    reference_embedding: Optional[np.ndarray] = None
    identity_verified: bool = False
    identity_confidence: float = 0.0
    identity_mismatch_streak: int = 0
    yolo_person_miss_streak: int = 0
    multiple_face_streak: int = 0
    # Monotonic timestamp of the last MULTIPLE_FACE_DETECTED report, used to
    # throttle re-reports of a continuously-present second person.
    last_multiple_face_alert: float = 0.0
    no_face_streak: int = 0


def _now() -> float:
    import time
    return time.monotonic()
