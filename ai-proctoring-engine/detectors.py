"""
AI Proctoring Engine - Detection modules
Handles: YOLOv8 person/phone detection, face verification, head pose, eye tracking, noise detection
"""
import cv2
import numpy as np
import mediapipe as mp
import logging
import math
from dataclasses import dataclass, field
from typing import Optional

logger = logging.getLogger(__name__)

# ─── Data Classes ──────────────────────────────────────────────

@dataclass
class DetectionResult:
    violation_type: Optional[str] = None
    confidence: float = 0.0
    details: str = ""
    detected: bool = False


@dataclass
class SessionState:
    """Tracks per-student detection state across frames."""
    eye_closed_frames: int = 0
    look_away_frames: int = 0
    frame_count: int = 0
    last_face_location: Optional[tuple] = None
    reference_embedding: Optional[np.ndarray] = None


# ─── YOLOv8 Detector ──────────────────────────────────────────

class YOLODetector:
    """Detects persons and mobile phones using YOLOv8."""

    def __init__(self, confidence: float = 0.5):
        self.confidence = confidence
        self.model = None
        self._loaded = False

    def _load_model(self):
        if self._loaded:
            return
        try:
            from ultralytics import YOLO
            self.model = YOLO("yolov8n.pt")
            self._loaded = True
            logger.info("YOLOv8 model loaded successfully")
        except Exception as e:
            logger.error(f"Failed to load YOLOv8 model: {e}")
            raise

    def detect(self, frame: np.ndarray) -> list[DetectionResult]:
        self._load_model()
        results = []

        try:
            detections = self.model(frame, conf=self.confidence, verbose=False)

            person_count = 0
            phone_detected = False

            for det in detections:
                for box in det.boxes:
                    cls_id = int(box.cls[0])
                    conf = float(box.conf[0])
                    class_name = self.model.names[cls_id]

                    if class_name == "person":
                        person_count += 1
                    elif class_name == "cell phone":
                        phone_detected = True
                        results.append(DetectionResult(
                            violation_type="MOBILE_PHONE_DETECTED",
                            confidence=conf,
                            details=f"Mobile phone detected with {conf:.1%} confidence",
                            detected=True
                        ))

            if person_count > 1:
                results.append(DetectionResult(
                    violation_type="MULTIPLE_PERSON_DETECTED",
                    confidence=0.9,
                    details=f"{person_count} persons detected in frame",
                    detected=True
                ))

            if person_count == 0:
                results.append(DetectionResult(
                    violation_type="NO_PERSON_DETECTED",
                    confidence=0.8,
                    details="No person detected in webcam frame",
                    detected=True
                ))

        except Exception as e:
            logger.error(f"YOLO detection error: {e}")

        return results


# ─── Face Verification ─────────────────────────────────────────

class FaceVerifier:
    """Verifies student identity using DeepFace."""

    def __init__(self, threshold: float = 0.6):
        self.threshold = threshold
        self._initialized = False

    def _ensure_init(self):
        if not self._initialized:
            try:
                from deepface import DeepFace
                self.DeepFace = DeepFace
                self._initialized = True
                logger.info("DeepFace initialized successfully")
            except Exception as e:
                logger.error(f"Failed to initialize DeepFace: {e}")
                raise

    def get_embedding(self, face_image: np.ndarray) -> Optional[np.ndarray]:
        self._ensure_init()
        try:
            embeddings = self.DeepFace.represent(
                face_image, model_name="Facenet", enforce_detection=False
            )
            if embeddings:
                return np.array(embeddings[0]["embedding"])
        except Exception as e:
            logger.error(f"Embedding extraction error: {e}")
        return None

    def verify(self, frame: np.ndarray, reference_embedding: np.ndarray) -> DetectionResult:
        self._ensure_init()
        try:
            current_embedding = self.get_embedding(frame)
            if current_embedding is None:
                return DetectionResult(
                    violation_type="NO_FACE_DETECTED",
                    confidence=0.8,
                    details="Could not detect face for verification",
                    detected=True
                )

            # Cosine similarity
            similarity = np.dot(reference_embedding, current_embedding) / (
                np.linalg.norm(reference_embedding) * np.linalg.norm(current_embedding)
            )

            if similarity < self.threshold:
                return DetectionResult(
                    violation_type="FACE_NOT_MATCHED",
                    confidence=float(1.0 - similarity),
                    details=f"Face mismatch detected (similarity: {similarity:.2f})",
                    detected=True
                )

            return DetectionResult(detected=False)

        except Exception as e:
            logger.error(f"Face verification error: {e}")
            return DetectionResult(detected=False)


# ─── Head Pose & Gaze Tracker ──────────────────────────────────

class HeadPoseTracker:
    """Tracks head pose and eye gaze using MediaPipe Face Mesh."""

    # Eye landmark indices for EAR calculation
    LEFT_EYE = [362, 385, 387, 263, 373, 380]
    RIGHT_EYE = [33, 160, 158, 133, 153, 144]

    def __init__(self, pose_threshold: float = 25.0, eye_threshold: float = 0.22):
        self.pose_threshold = pose_threshold
        self.eye_threshold = eye_threshold
        self.face_mesh = mp.solutions.face_mesh.FaceMesh(
            static_image_mode=False,
            max_num_faces=1,
            refine_landmarks=True,
            min_detection_confidence=0.5,
            min_tracking_confidence=0.5,
        )

    def _eye_aspect_ratio(self, landmarks, eye_indices, w, h):
        """Calculate Eye Aspect Ratio (EAR)."""
        pts = [(int(landmarks[i].x * w), int(landmarks[i].y * h)) for i in eye_indices]
        vertical1 = math.dist(pts[1], pts[5])
        vertical2 = math.dist(pts[2], pts[4])
        horizontal = math.dist(pts[0], pts[3])
        if horizontal == 0:
            return 0.3
        return (vertical1 + vertical2) / (2.0 * horizontal)

    def _estimate_head_pose(self, landmarks, w, h):
        """Estimate yaw and pitch from key facial landmarks."""
        nose = landmarks[1]
        left_ear = landmarks[234]
        right_ear = landmarks[454]
        forehead = landmarks[10]
        chin = landmarks[152]

        nose_x, nose_y = nose.x * w, nose.y * h
        left_x = left_ear.x * w
        right_x = right_ear.x * w
        fore_y = forehead.y * h
        chin_y = chin.y * h

        face_width = right_x - left_x
        if face_width == 0:
            return 0, 0

        # Yaw: how far nose deviates from center
        center_x = (left_x + right_x) / 2
        yaw = ((nose_x - center_x) / (face_width / 2)) * 45

        # Pitch: vertical position of nose relative to face height
        face_height = chin_y - fore_y
        if face_height == 0:
            return yaw, 0
        center_y = (fore_y + chin_y) / 2
        pitch = ((nose_y - center_y) / (face_height / 2)) * 45

        return yaw, pitch

    def analyze(self, frame: np.ndarray, session_state: SessionState) -> list[DetectionResult]:
        results = []
        h, w = frame.shape[:2]

        rgb_frame = cv2.cvtColor(frame, cv2.COLOR_BGR2RGB)
        mesh_results = self.face_mesh.process(rgb_frame)

        if not mesh_results.multi_face_landmarks:
            session_state.eye_closed_frames = 0
            return results

        landmarks = mesh_results.multi_face_landmarks[0].landmark

        # Head pose
        yaw, pitch = self._estimate_head_pose(landmarks, w, h)
        if abs(yaw) > self.pose_threshold or abs(pitch) > self.pose_threshold:
            session_state.look_away_frames += 1
            if session_state.look_away_frames >= 15:
                direction = ""
                if yaw > self.pose_threshold:
                    direction = "right"
                elif yaw < -self.pose_threshold:
                    direction = "left"
                elif pitch > self.pose_threshold:
                    direction = "down"
                elif pitch < -self.pose_threshold:
                    direction = "up"
                results.append(DetectionResult(
                    violation_type="LOOKING_AWAY",
                    confidence=min(abs(yaw), abs(pitch)) / 45.0,
                    details=f"Student looking {direction} (yaw: {yaw:.1f}°, pitch: {pitch:.1f}°)",
                    detected=True
                ))
                session_state.look_away_frames = 0
        else:
            session_state.look_away_frames = 0

        # Eye blink / closed detection
        left_ear = self._eye_aspect_ratio(landmarks, self.LEFT_EYE, w, h)
        right_ear = self._eye_aspect_ratio(landmarks, self.RIGHT_EYE, w, h)
        avg_ear = (left_ear + right_ear) / 2.0

        if avg_ear < self.eye_threshold:
            session_state.eye_closed_frames += 1
            if session_state.eye_closed_frames >= 10:
                results.append(DetectionResult(
                    violation_type="EYES_CLOSED",
                    confidence=0.85,
                    details=f"Eyes closed for extended period (EAR: {avg_ear:.3f})",
                    detected=True
                ))
                session_state.eye_closed_frames = 0
        else:
            session_state.eye_closed_frames = 0

        return results


# ─── Noise Detector ────────────────────────────────────────────

class NoiseDetector:
    """Analyzes audio levels for suspicious noise."""

    def __init__(self, threshold: float = 0.7):
        self.threshold = threshold

    def analyze(self, audio_data: bytes, sample_rate: int = 16000) -> DetectionResult:
        try:
            audio_array = np.frombuffer(audio_data, dtype=np.int16).astype(np.float32)
            if len(audio_array) == 0:
                return DetectionResult(detected=False)

            audio_array /= 32768.0  # Normalize
            rms = np.sqrt(np.mean(audio_array ** 2))

            if rms > self.threshold:
                return DetectionResult(
                    violation_type="NOISE_DETECTED",
                    confidence=min(float(rms), 1.0),
                    details=f"Suspicious audio detected (RMS level: {rms:.3f})",
                    detected=True
                )
        except Exception as e:
            logger.error(f"Noise detection error: {e}")

        return DetectionResult(detected=False)


# ─── Composite Analyzer ───────────────────────────────────────

class ProctoringAnalyzer:
    """Orchestrates all detection modules for a proctoring session."""

    def __init__(self, config: dict):
        self.yolo = YOLODetector(confidence=config.get("yolo_confidence", 0.5))
        self.face_verifier = FaceVerifier(threshold=config.get("face_match_threshold", 0.6))
        self.head_tracker = HeadPoseTracker(
            pose_threshold=config.get("head_pose_threshold", 25.0),
            eye_threshold=config.get("eye_closed_threshold", 0.22),
        )
        self.noise_detector = NoiseDetector(threshold=config.get("noise_threshold", 0.7))
        self.sessions: dict[str, SessionState] = {}

    def get_or_create_session(self, session_id: str) -> SessionState:
        if session_id not in self.sessions:
            self.sessions[session_id] = SessionState()
        return self.sessions[session_id]

    def set_reference_embedding(self, session_id: str, embedding: np.ndarray):
        session = self.get_or_create_session(session_id)
        session.reference_embedding = embedding

    def analyze_frame(self, session_id: str, frame: np.ndarray) -> list[dict]:
        session = self.get_or_create_session(session_id)
        session.frame_count += 1
        violations = []

        # 1. YOLO: person count + phone detection
        yolo_results = self.yolo.detect(frame)
        for r in yolo_results:
            if r.detected:
                violations.append(self._to_dict(r))

        # 2. Face verification (every 10th frame to reduce compute)
        if session.reference_embedding is not None and session.frame_count % 10 == 0:
            face_result = self.face_verifier.verify(frame, session.reference_embedding)
            if face_result.detected:
                violations.append(self._to_dict(face_result))

        # 3. Head pose & eye tracking
        head_results = self.head_tracker.analyze(frame, session)
        for r in head_results:
            if r.detected:
                violations.append(self._to_dict(r))

        return violations

    def analyze_audio(self, session_id: str, audio_data: bytes) -> list[dict]:
        result = self.noise_detector.analyze(audio_data)
        if result.detected:
            return [self._to_dict(result)]
        return []

    def remove_session(self, session_id: str):
        self.sessions.pop(session_id, None)

    @staticmethod
    def _to_dict(result: DetectionResult) -> dict:
        return {
            "violationType": result.violation_type,
            "confidence": round(result.confidence, 3),
            "details": result.details,
        }
