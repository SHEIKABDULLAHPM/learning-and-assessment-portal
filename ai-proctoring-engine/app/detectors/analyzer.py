import logging
import threading
from typing import Dict, List, Optional

import cv2
import numpy as np

import config
from app.detectors.face_verifier import FaceVerifier
from app.detectors.head_pose_tracker import HeadPoseTracker
from app.detectors.models import DetectionResult, SessionState
from app.detectors.noise_detector import NoiseDetector
from app.detectors.yolo_detector import YOLODetector

logger = logging.getLogger(__name__)


class ProctoringAnalyzer:
    def __init__(self, cfg: dict) -> None:
        self.face_verify_interval = int(cfg.get("face_verify_interval", config.FACE_VERIFY_INTERVAL))
        self.head_pose_interval = int(cfg.get("head_pose_interval", config.HEAD_POSE_INTERVAL))
        self.max_processing_width = int(cfg.get("max_processing_width", config.MAX_PROCESSING_WIDTH))
        self.person_miss_threshold = 3

        self.yolo = YOLODetector(
            confidence=cfg.get("yolo_confidence", config.YOLO_CONFIDENCE),
            model_name=cfg.get("yolo_model", config.YOLO_MODEL),
            imgsz=cfg.get("yolo_imgsz", config.YOLO_IMGSZ),
            device=cfg.get("yolo_device", config.YOLO_DEVICE),
        )
        self.face_verifier = FaceVerifier(
            threshold=cfg.get("face_match_threshold", config.FACE_MATCH_THRESHOLD)
        )
        self.head_tracker = HeadPoseTracker(
            pose_threshold=cfg.get("head_pose_threshold", config.HEAD_POSE_THRESHOLD),
            eye_threshold=cfg.get("eye_closed_threshold", config.EYE_CLOSED_THRESHOLD),
            look_away_limit=15,
            eye_closed_limit=cfg.get("eye_closed_consecutive_frames", config.EYE_CLOSED_CONSECUTIVE_FRAMES)
        )
        self.noise_detector = NoiseDetector(
            threshold=cfg.get("noise_threshold", config.NOISE_THRESHOLD)
        )

        self._sessions: Dict[str, SessionState] = {}
        self._session_lock = threading.RLock()
        self._warmup_complete = False

    def get_or_create_session(self, session_id: str) -> SessionState:
        with self._session_lock:
            session = self._sessions.get(session_id)
            if session is None:
                session = SessionState()
                self._sessions[session_id] = session
            return session

    def warmup(self) -> None:
        try:
            self.yolo.ensure_loaded()
            self.face_verifier.ensure_ready()
            dummy = self._create_synthetic_face()
            self.face_verifier.get_embedding_with_confidence(dummy)
            self._warmup_complete = True
        except Exception as exc:
            logger.warning("Model warmup failed: %s", exc)
            self._warmup_complete = False

    @staticmethod
    def _create_synthetic_face() -> np.ndarray:
        h, w = 480, 640
        frame = np.ones((h, w, 3), dtype=np.uint8) * 180
        center_x, center_y = w // 2, h // 2
        cv2.ellipse(frame, (center_x, center_y), (100, 130), 0, 0, 360, (210, 190, 180), -1)
        cv2.circle(frame, (center_x - 35, center_y - 30), 18, (60, 50, 40), -1)
        cv2.circle(frame, (center_x + 35, center_y - 30), 18, (60, 50, 40), -1)
        cv2.ellipse(frame, (center_x, center_y + 30), (45, 22), 0, 0, 180, (80, 60, 50), 3)
        return frame

    def model_status(self) -> Dict[str, object]:
        return {
            "yoloLoaded": self.yolo.is_loaded(),
            "faceModelReady": self.face_verifier.is_ready(),
            "warmupComplete": self._warmup_complete,
        }

    def _resize_for_processing(self, frame: np.ndarray) -> np.ndarray:
        h, w = frame.shape[:2]
        if w <= self.max_processing_width:
            return frame

        target_h = max(1, int(h * (self.max_processing_width / w)))
        return cv2.resize(frame, (self.max_processing_width, target_h), interpolation=cv2.INTER_AREA)

    def set_reference_embedding(self, session_id: str, embedding: np.ndarray) -> None:
        """Set the reference embedding for a session."""
        with self._session_lock:
            session = self.get_or_create_session(session_id)
            session.reference_embedding = embedding
            logger.info("Reference embedding set for session %s", session_id)

    def analyze_frame(self, session_id: str, frame: np.ndarray) -> List[dict]:
        if frame is None or frame.size == 0:
            return []

        state = self.get_or_create_session(session_id)
        state.frame_count += 1

        violations: List[dict] = []
        processing_frame = self._resize_for_processing(frame)

        yolo_results, person_count = self.yolo.detect(processing_frame)
        for result in yolo_results:
            if result.detected:
                violations.append(self._to_dict(result))

        if person_count == 0:
            state.yolo_person_miss_streak += 1
            if state.yolo_person_miss_streak >= self.person_miss_threshold:
                violations.append(
                    self._to_dict(
                        DetectionResult(
                            violation_type="NO_PERSON_DETECTED",
                            confidence=1.0,
                            severity="HIGH",
                            details="Candidate has left the camera field of view",
                            detected=True,
                        )
                    )
                )
        else:
            state.yolo_person_miss_streak = 0

        has_person = person_count > 0

        if (
            has_person
            and state.reference_embedding is not None
            and self.face_verify_interval > 0
            and state.frame_count % self.face_verify_interval == 0
        ):
            face_result = self.face_verifier.verify(processing_frame, state.reference_embedding)
            if face_result.detected:
                violations.append(self._to_dict(face_result))

        if (
            has_person
            and self.head_pose_interval > 0
            and state.frame_count % self.head_pose_interval == 0
        ):
            head_results = self.head_tracker.analyze(processing_frame, state)
            for result in head_results:
                if result.detected:
                    violations.append(self._to_dict(result))

        behavior_violation = self._analyze_behavior_pattern(state, violations)
        if behavior_violation:
            violations.append(self._to_dict(behavior_violation))

        return violations

    def _analyze_behavior_pattern(
        self, state: SessionState, violations: List[dict]
    ) -> Optional[DetectionResult]:
        v_types = {v["violationType"] for v in violations}

        if "NO_PERSON_DETECTED" in v_types or "FACE_MISMATCH" in v_types:
            state.no_person_streak += 1
        else:
            state.no_person_streak = max(0, state.no_person_streak - 1)

        if "LOOKING_AWAY" in v_types:
            state.looking_away_events += 1
        else:
            state.looking_away_events = max(0, state.looking_away_events - 1)

        if state.no_person_streak >= 6:
            return DetectionResult(
                violation_type="SUSPICIOUS_ABSENCE",
                confidence=1.0,
                severity="HIGH",
                details="Candidate not present or face obscured for extended period",
                detected=True,
            )

        if state.looking_away_events >= 10:
            return DetectionResult(
                violation_type="PROLONGED_GAZE_DEVIATION",
                confidence=0.9,
                severity="MEDIUM",
                details="Candidate consistently looking away from screen",
                detected=True,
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
