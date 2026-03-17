"""
Composite analyser that orchestrates all detection modules.

``ProctoringAnalyzer`` is configured once at startup and shared across
requests via the Flask application context.
"""
import logging
from typing import Dict, List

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
        self.yolo = YOLODetector(
            confidence=cfg.get("yolo_confidence", config.YOLO_CONFIDENCE)
        )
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

        return violations

    def analyze_audio(self, session_id: str, audio_data: bytes) -> List[dict]:
        """Run the noise detector against raw PCM *audio_data*."""
        result = self.noise_detector.analyze(audio_data)
        return [self._to_dict(result)] if result.detected else []

    # ── Helpers ───────────────────────────────────────────────────

    @staticmethod
    def _to_dict(result: DetectionResult) -> dict:
        return {
            "violationType": result.violation_type,
            "confidence": round(result.confidence, 3),
            "details": result.details,
        }
