<<<<<<< Updated upstream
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
    reference_embedding: Optional[np.ndarray] = None
=======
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
    reference_embedding: Optional[np.ndarray] = None
>>>>>>> Stashed changes
