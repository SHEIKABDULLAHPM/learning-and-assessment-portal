<<<<<<< Updated upstream
"""
Composite analyser that orchestrates all detection modules.

``ProctoringAnalyzer`` is configured once at startup and shared across
requests via the Flask application context.
"""
import logging
from typing import Dict, List, Optional

import numpy as np

import config
from app.detectors.models import DetectionResult, SessionState
from app.detectors.yolo_detector import YOLODetector
from app.detectors.face_verifier import FaceVerifier
from app.detectors.head_pose_tracker import HeadPoseTracker
from app.detectors.noise_detector import NoiseDetector

logger = logging.getLogger(__name__)

# Face-verification runs every Nth frame to keep CPU load manageable
_FACE_VERIFY_INTERVAL = 10


class ProctoringAnalyzer:
    """Orchestrates YOLO, face verification, head-pose, and noise detectors.

    One shared instance is created by the application factory and stored
    on ``flask.current_app.analyzer``.
    """

    def __init__(self, cfg: dict) -> None:
=======
"""
Composite analyser that orchestrates all detection modules.

``ProctoringAnalyzer`` is configured once at startup and shared across
requests via the Flask application context.
"""
import logging
from typing import Dict, List, Optional

import numpy as np

import config
from app.detectors.models import DetectionResult, SessionState
from app.detectors.yolo_detector import YOLODetector
from app.detectors.face_verifier import FaceVerifier
from app.detectors.head_pose_tracker import HeadPoseTracker
from app.detectors.noise_detector import NoiseDetector

logger = logging.getLogger(__name__)

# Face-verification runs every Nth frame to keep CPU load manageable
_FACE_VERIFY_INTERVAL = 10


class ProctoringAnalyzer:
    """Orchestrates YOLO, face verification, head-pose, and noise detectors.

    One shared instance is created by the application factory and stored
    on ``flask.current_app.analyzer``.
    """

    def __init__(self, cfg: dict) -> None:
>>>>>>> Stashed changes
        self.yolo = YOLODetector(
            confidence=cfg.get("yolo_confidence", config.YOLO_CONFIDENCE),
            model_name=cfg.get("yolo_model", config.YOLO_MODEL),
            device=cfg.get("yolo_device", config.YOLO_DEVICE),
            imgsz=cfg.get("yolo_imgsz", config.YOLO_IMGSZ),
        )
<<<<<<< Updated upstream
        self.face_verifier = FaceVerifier(
            threshold=cfg.get("face_match_threshold", config.FACE_MATCH_THRESHOLD)
        )
        self.head_tracker = HeadPoseTracker(
            pose_threshold=cfg.get("head_pose_threshold", config.HEAD_POSE_THRESHOLD),
            eye_threshold=cfg.get("eye_closed_threshold", config.EYE_CLOSED_THRESHOLD),
        )
        self.noise_detector = NoiseDetector(
            threshold=cfg.get("noise_threshold", config.NOISE_THRESHOLD)
        )
        self._sessions: Dict[str, SessionState] = {}

    # ── Session management ────────────────────────────────────────

    def get_or_create_session(self, session_id: str) -> SessionState:
        if session_id not in self._sessions:
            self._sessions[session_id] = SessionState()
        return self._sessions[session_id]

    def set_reference_embedding(self, session_id: str, embedding: np.ndarray) -> None:
        state = self.get_or_create_session(session_id)
        state.reference_embedding = embedding

    def remove_session(self, session_id: str) -> None:
        self._sessions.pop(session_id, None)

    # ── Analysis ──────────────────────────────────────────────────

    def analyze_frame(self, session_id: str, frame: np.ndarray) -> List[dict]:
        """Run all visual detectors against *frame* and return violation dicts."""
        state = self.get_or_create_session(session_id)
        state.frame_count += 1
        violations: List[dict] = []

        # 1. YOLO: person-count and phone detection
        for result in self.yolo.detect(frame):
            if result.detected:
                violations.append(self._to_dict(result))

        # 2. Face verification (every Nth frame to reduce compute)
        if (
            state.reference_embedding is not None
            and state.frame_count % _FACE_VERIFY_INTERVAL == 0
        ):
            result = self.face_verifier.verify(frame, state.reference_embedding)
            if result.detected:
                violations.append(self._to_dict(result))

        # 3. Head-pose and eye-gaze tracking
        for result in self.head_tracker.analyze(frame, state):
            if result.detected:
                violations.append(self._to_dict(result))

        behavior_violation = self._analyze_behavior_pattern(state, violations)
        if behavior_violation is not None:
            violations.append(self._to_dict(behavior_violation))

        return violations

    def analyze_audio(self, session_id: str, audio_data: bytes) -> List[dict]:
        """Run the noise detector against raw PCM *audio_data*."""
        results = self.noise_detector.analyze(audio_data)
        return [self._to_dict(result) for result in results if result.detected]

    def _analyze_behavior_pattern(self, state: SessionState, violations: List[dict]) -> Optional[DetectionResult]:
        violation_types = {str(v.get("violationType", "")).upper() for v in violations}

        if "NO_PERSON_DETECTED" in violation_types or "NO_FACE_DETECTED" in violation_types:
            state.no_person_streak += 1
        else:
            state.no_person_streak = 0

        if "LOOKING_AWAY" in violation_types:
            state.looking_away_events += 1
        else:
            state.looking_away_events = max(0, state.looking_away_events - 1)

        suspicious_hits = {
            "MOBILE_PHONE_DETECTED",
            "BOOK_DETECTED",
            "SECOND_DEVICE_DETECTED",
            "MULTIPLE_PERSON_DETECTED",
        }
        if violation_types.intersection(suspicious_hits):
            state.recent_violation_frames += 1
        else:
            state.recent_violation_frames = max(0, state.recent_violation_frames - 1)

        if state.behavior_cooldown_frames > 0:
            state.behavior_cooldown_frames -= 1
            return None

        if state.no_person_streak >= 4 or state.looking_away_events >= 3 or state.recent_violation_frames >= 3:
            state.behavior_cooldown_frames = 40
            state.looking_away_events = 0
            state.recent_violation_frames = 0
            return DetectionResult(
                violation_type="SUSPICIOUS_BEHAVIOR_PATTERN",
                confidence=0.86,
                severity="HIGH",
                details=(
                    "Repeated suspicious behavior pattern detected "
                    f"(off-frame streak: {state.no_person_streak}, "
                    f"look-away events: {state.looking_away_events})"
                ),
                detected=True,
            )

        return None

    # ── Helpers ───────────────────────────────────────────────────

    @staticmethod
    def _to_dict(result: DetectionResult) -> dict:
        return {
            "violationType": result.violation_type,
            "confidence": round(result.confidence, 3),
            "severity": result.severity,
            "details": result.details,
        }
=======
        self.face_verifier = FaceVerifier(
            threshold=cfg.get("face_match_threshold", config.FACE_MATCH_THRESHOLD)
        )
        self.head_tracker = HeadPoseTracker(
            pose_threshold=cfg.get("head_pose_threshold", config.HEAD_POSE_THRESHOLD),
            eye_threshold=cfg.get("eye_closed_threshold", config.EYE_CLOSED_THRESHOLD),
        )
        self.noise_detector = NoiseDetector(
            threshold=cfg.get("noise_threshold", config.NOISE_THRESHOLD)
        )
        self._sessions: Dict[str, SessionState] = {}

    # ── Session management ────────────────────────────────────────

    def get_or_create_session(self, session_id: str) -> SessionState:
        if session_id not in self._sessions:
            self._sessions[session_id] = SessionState()
        return self._sessions[session_id]

    def set_reference_embedding(self, session_id: str, embedding: np.ndarray) -> None:
        state = self.get_or_create_session(session_id)
        state.reference_embedding = embedding

    def remove_session(self, session_id: str) -> None:
        self._sessions.pop(session_id, None)

    # ── Analysis ──────────────────────────────────────────────────

    def analyze_frame(self, session_id: str, frame: np.ndarray) -> List[dict]:
        """Run all visual detectors against *frame* and return violation dicts."""
        state = self.get_or_create_session(session_id)
        state.frame_count += 1
        violations: List[dict] = []

        # 1. YOLO: person-count and phone detection
        for result in self.yolo.detect(frame):
            if result.detected:
                violations.append(self._to_dict(result))

        # 2. Face verification (every Nth frame to reduce compute)
        if (
            state.reference_embedding is not None
            and state.frame_count % _FACE_VERIFY_INTERVAL == 0
        ):
            result = self.face_verifier.verify(frame, state.reference_embedding)
            if result.detected:
                violations.append(self._to_dict(result))

        # 3. Head-pose and eye-gaze tracking
        for result in self.head_tracker.analyze(frame, state):
            if result.detected:
                violations.append(self._to_dict(result))

        behavior_violation = self._analyze_behavior_pattern(state, violations)
        if behavior_violation is not None:
            violations.append(self._to_dict(behavior_violation))

        return violations

    def analyze_audio(self, session_id: str, audio_data: bytes) -> List[dict]:
        """Run the noise detector against raw PCM *audio_data*."""
        results = self.noise_detector.analyze(audio_data)
        return [self._to_dict(result) for result in results if result.detected]

    def _analyze_behavior_pattern(self, state: SessionState, violations: List[dict]) -> Optional[DetectionResult]:
        violation_types = {str(v.get("violationType", "")).upper() for v in violations}

        if "NO_PERSON_DETECTED" in violation_types or "NO_FACE_DETECTED" in violation_types:
            state.no_person_streak += 1
        else:
            state.no_person_streak = 0

        if "LOOKING_AWAY" in violation_types:
            state.looking_away_events += 1
        else:
            state.looking_away_events = max(0, state.looking_away_events - 1)

        suspicious_hits = {
            "MOBILE_PHONE_DETECTED",
            "BOOK_DETECTED",
            "SECOND_DEVICE_DETECTED",
            "MULTIPLE_PERSON_DETECTED",
        }
        if violation_types.intersection(suspicious_hits):
            state.recent_violation_frames += 1
        else:
            state.recent_violation_frames = max(0, state.recent_violation_frames - 1)

        if state.behavior_cooldown_frames > 0:
            state.behavior_cooldown_frames -= 1
            return None

        if state.no_person_streak >= 4 or state.looking_away_events >= 3 or state.recent_violation_frames >= 3:
            state.behavior_cooldown_frames = 40
            state.looking_away_events = 0
            state.recent_violation_frames = 0
            return DetectionResult(
                violation_type="SUSPICIOUS_BEHAVIOR_PATTERN",
                confidence=0.86,
                severity="HIGH",
                details=(
                    "Repeated suspicious behavior pattern detected "
                    f"(off-frame streak: {state.no_person_streak}, "
                    f"look-away events: {state.looking_away_events})"
                ),
                detected=True,
            )

        return None

    # ── Helpers ───────────────────────────────────────────────────

    @staticmethod
    def _to_dict(result: DetectionResult) -> dict:
        return {
            "violationType": result.violation_type,
            "confidence": round(result.confidence, 3),
            "severity": result.severity,
            "details": result.details,
        }
>>>>>>> Stashed changes
