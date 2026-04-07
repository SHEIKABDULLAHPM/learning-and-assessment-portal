import logging
import threading
import cv2
import numpy as np
from typing import Dict, List, Optional
import config
from app.detectors.models import DetectionResult, SessionState
from app.detectors.yolo_detector import YOLODetector
from app.detectors.face_verifier import FaceVerifier
from app.detectors.head_pose_tracker import HeadPoseTracker
from app.detectors.noise_detector import NoiseDetector

logger = logging.getLogger(__name__)

# Face-verification is the heaviest; run only every 15 frames (approx 1.5 seconds)
_FACE_VERIFY_INTERVAL = 15 

class ProctoringAnalyzer:
    def __init__(self, cfg: dict) -> None:
        # Initialize Detectors
        self.yolo = YOLODetector(
            confidence=cfg.get("yolo_confidence", config.YOLO_CONFIDENCE),
            model_name=cfg.get("yolo_model", config.YOLO_MODEL),
            imgsz=cfg.get("yolo_imgsz", config.YOLO_IMGSZ),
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
        self._session_lock = threading.Lock()  # Protect session dict from concurrent requests

    def get_or_create_session(self, session_id: str) -> SessionState:
        with self._session_lock:
            if session_id not in self._sessions:
                self._sessions[session_id] = SessionState()
            return self._sessions[session_id]

    def set_reference_embedding(self, session_id: str, embedding: np.ndarray) -> None:
        """Set the reference embedding for a session."""
        with self._session_lock:
            session = self.get_or_create_session(session_id)
            session.reference_embedding = embedding
            logger.info(f"Reference embedding set for session {session_id}")

    def analyze_frame(self, session_id: str, frame: np.ndarray) -> List[dict]:
        state = self.get_or_create_session(session_id)
        state.frame_count += 1
        violations: List[dict] = []

        # OPTIMIZATION: Downscale frame once for all detectors
        # Most models work best at 640x480 or 640x640. 
        # This drastically reduces the time spent in cv2.cvtColor and GPU uploads.
        h, w = frame.shape[:2]
        if w > 640:
            processing_frame = cv2.resize(frame, (640, int(h * (640 / w))))
        else:
            processing_frame = frame

        # 1. YOLO (Fastest on GPU)
        yolo_results = self.yolo.detect(processing_frame)
        for result in yolo_results:
            if result.detected:
                violations.append(self._to_dict(result))

        # 2. Face Verification (Heavy - Skip logic)
        # We only run this if YOLO actually sees a person to avoid DeepFace errors
        has_person = any(v["violationType"] != "NO_PERSON_DETECTED" for v in violations)
        
        if (state.reference_embedding is not None 
            and state.frame_count % _FACE_VERIFY_INTERVAL == 0 
            and has_person):
            
            face_result = self.face_verifier.verify(processing_frame, state.reference_embedding)
            if face_result.detected:
                violations.append(self._to_dict(face_result))

        # 3. Head-pose Tracking (MediaPipe is CPU intensive but stable)
        head_results = self.head_tracker.analyze(processing_frame, state)
        for result in head_results:
            if result.detected:
                violations.append(self._to_dict(result))

        # 4. Pattern Analysis
        behavior_violation = self._analyze_behavior_pattern(state, violations)
        if behavior_violation:
            violations.append(self._to_dict(behavior_violation))

        return violations

    def _analyze_behavior_pattern(self, state: SessionState, violations: List[dict]) -> Optional[DetectionResult]:
        v_types = {v["violationType"] for v in violations}

        # Handle streaks for absence
        if "NO_PERSON_DETECTED" in v_types or "FACE_MISMATCH" in v_types:
            state.no_person_streak += 1
        else:
            state.no_person_streak = max(0, state.no_person_streak - 1)

        # Handle gaze patterns
        if "LOOKING_AWAY" in v_types:
            state.looking_away_events += 1
        else:
            state.looking_away_events = max(0, state.looking_away_events - 1)

        # Trigger composite violation if streaks are high
        if state.no_person_streak >= 10: # ~1 second of absence
            return DetectionResult(
                violation_type="SUSPICIOUS_ABSENCE",
                confidence=1.0,
                severity="HIGH",
                details="Candidate not present or face obscured for extended period",
                detected=True
            )

        if state.looking_away_events >= 15: # Prolonged looking away
            return DetectionResult(
                violation_type="PROLONGED_GAZE_DEVIATION",
                confidence=0.9,
                severity="MEDIUM",
                details="Candidate consistently looking away from screen",
                detected=True
            )

        return None

    def analyze_audio(self, session_id: str, audio_data: bytes) -> List[dict]:
        results = self.noise_detector.analyze(audio_data)
        return [self._to_dict(result) for result in results if result.detected]

    def remove_session(self, session_id: str) -> None:
        with self._session_lock:
            self._sessions.pop(session_id, None)

    @staticmethod
    def _to_dict(result: DetectionResult) -> dict:
        return {
            "violationType": result.violation_type,
            "confidence": float(result.confidence),
            "severity": result.severity,
            "details": result.details,
        }