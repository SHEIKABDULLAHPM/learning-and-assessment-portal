import logging
import threading
import time
from typing import Dict, List, Optional

import cv2
import numpy as np

import config
from app.detectors.face_verifier import FaceVerifier, _MIN_FACE_CONFIDENCE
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
        self.person_miss_threshold = int(cfg.get("person_miss_threshold", config.PERSON_MISS_THRESHOLD))
        self.face_presence_fallback = bool(cfg.get("face_presence_fallback", config.FACE_PRESENCE_FALLBACK_ENABLED))
        self.face_presence_fallback_interval = int(cfg.get("face_presence_fallback_interval", config.FACE_PRESENCE_FALLBACK_INTERVAL))
        self.multiple_face_consecutive_frames = int(cfg.get("multiple_face_consecutive_frames", config.MULTIPLE_FACE_CONSECUTIVE_FRAMES))
        self.multiple_face_cooldown_seconds = float(cfg.get("multiple_face_cooldown_seconds", config.MULTIPLE_FACE_COOLDOWN_SECONDS))
        self.no_face_consecutive_frames = int(cfg.get("no_face_consecutive_frames", config.NO_FACE_CONSECUTIVE_FRAMES))
        self.look_away_consecutive_frames = int(cfg.get("look_away_consecutive_frames", config.LOOK_AWAY_CONSECUTIVE_FRAMES))
        self.continuous_profile_match = bool(cfg.get("continuous_profile_match", config.CONTINUOUS_PROFILE_MATCH_ENABLED))
        self.identity_mismatch_consecutive_frames = int(cfg.get("identity_mismatch_consecutive_frames", config.IDENTITY_MISMATCH_CONSECUTIVE_FRAMES))
        self.identity_mismatch_severity = str(cfg.get("identity_mismatch_severity", config.IDENTITY_MISMATCH_SEVERITY))
        # Idle analyzer state is evicted after this many seconds without a frame.
        # Mirrors SessionStore's TTL so sessions that were stopped (or TTL-evicted
        # from the REST store) do not leak SessionState entries indefinitely.
        self.session_ttl_seconds = int(cfg.get("session_ttl_seconds", config.SESSION_TTL_SECONDS))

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
            look_away_limit=self.look_away_consecutive_frames,
            eye_closed_limit=cfg.get("eye_closed_consecutive_frames", config.EYE_CLOSED_CONSECUTIVE_FRAMES)
        )
        self.noise_detector = NoiseDetector(
            threshold=cfg.get("noise_threshold", config.NOISE_THRESHOLD)
        )

        self._sessions: Dict[str, SessionState] = {}
        self._session_lock = threading.RLock()
        self._warmup_complete = False

    def _evict_expired_sessions(self) -> None:
        """Drop analyzer state idle beyond the TTL (called under _session_lock)."""
        if not self._sessions:
            return
        cutoff = time.monotonic() - self.session_ttl_seconds
        expired = [sid for sid, s in self._sessions.items() if s.last_activity < cutoff]
        for sid in expired:
            self._sessions.pop(sid, None)
        if expired:
            logger.info("Evicting idle analyzer sessions: %s", expired)

    def get_or_create_session(self, session_id: str) -> SessionState:
        with self._session_lock:
            self._evict_expired_sessions()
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
        """Set the registration (live-capture) reference embedding for a session."""
        with self._session_lock:
            session = self.get_or_create_session(session_id)
            session.reference_embedding = embedding
            session.registration_embedding = embedding
            logger.info("Registration embedding set for session %s", session_id)

    def set_identity(self, session_id: str, verified: bool, confidence: float) -> None:
        """Seed/inject the continuous identity state for a session.

        Used right after a successful face registration so the first (and any
        pre-first-verification) frame does not report a false
        identity=False/0.0 before the first interval-based verification has run.
        """
        with self._session_lock:
            session = self.get_or_create_session(session_id)
            session.identity_verified = bool(verified)
            session.identity_confidence = float(confidence)
            if verified:
                session.identity_mismatch_streak = 0
            logger.info(
                "Identity seeded for session %s: verified=%s confidence=%.3f",
                session_id, bool(verified), float(confidence),
            )

    def set_profile_embedding(self, session_id: str, embedding: np.ndarray) -> None:
        """Set the authoritative profile-photo embedding for a session."""
        with self._session_lock:
            session = self.get_or_create_session(session_id)
            session.profile_embedding = embedding
            logger.info("Profile embedding set for session %s", session_id)

    def identity_status(self, session_id: str):
        """Return the latest continuous identity verification status."""
        with self._session_lock:
            session = self._sessions.get(session_id)
            if session is None:
                return {"identityVerified": False, "identityConfidence": 0.0}
            return {
                "identityVerified": bool(session.identity_verified),
                "identityConfidence": round(float(session.identity_confidence or 0.0), 3),
            }

    def analyze_frame(self, session_id: str, frame: np.ndarray) -> List[dict]:
        if frame is None or frame.size == 0:
            return []

        state = self.get_or_create_session(session_id)
        state.frame_count += 1
        state.last_activity = time.monotonic()

        violations: List[dict] = []
        processing_frame = self._resize_for_processing(frame)

        yolo_results, person_count = self.yolo.detect(processing_frame)

        # Debounce multiple-face alerts: require several consecutive frames with
        # more than one person so a single-frame YOLO glitch cannot fire an alert.
        # The streak DECAYS (instead of hard-resetting) when a frame reports a
        # single person, so a brief flicker of a real second occupant does not
        # restart the debounce window forever.
        multiple_face_present = any(r.violation_type == "MULTIPLE_FACE_DETECTED" for r in yolo_results)
        if multiple_face_present:
            state.multiple_face_streak += 1
        else:
            state.multiple_face_streak = max(0, state.multiple_face_streak - 1)

        for result in yolo_results:
            if not result.detected:
                continue
            if result.violation_type == "MULTIPLE_FACE_DETECTED":
                if state.multiple_face_streak < self.multiple_face_consecutive_frames:
                    continue
                # Report once per episode rather than once per processed frame.
                now = time.monotonic()
                if now - state.last_multiple_face_alert < self.multiple_face_cooldown_seconds:
                    continue
                state.last_multiple_face_alert = now
            violations.append(self._to_dict(result))

        has_person = person_count > 0

        # Face-presence fallback: when YOLO misses a person but the candidate's
        # face is clearly visible, treat the candidate as present so brief
        # detection flicker or distant seating does not trigger absence alerts.
        if (
            not has_person
            and self.face_presence_fallback
            and state.frame_count % self.face_presence_fallback_interval == 0
        ):
            _, face_conf = self.face_verifier.get_embedding_with_confidence(processing_frame)
            if (face_conf or 0.0) >= _MIN_FACE_CONFIDENCE:
                has_person = True

        if not has_person:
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

        if (
            has_person
            and (state.reference_embedding is not None or state.profile_embedding is not None)
            and self.face_verify_interval > 0
            and state.frame_count % self.face_verify_interval == 0
        ):
            # Continuous identity verification. The current frame is compared
            # against BOTH the start-of-exam registered capture and the student's
            # authoritative profile photo. Matching either proves the SAME person
            # who passed registration (and therefore matches the profile) is still
            # in front of the camera.
            references = [("registration", state.reference_embedding)]
            if self.continuous_profile_match and state.profile_embedding is not None:
                references.append(("profile", state.profile_embedding))

            matched_name, best_similarity, face_conf = self.face_verifier.verify_multi(
                processing_frame, references
            )

            if matched_name is None and face_conf is None:
                # No face detectable on this frame — a single missed frame (motion
                # blur, brief head turn, lighting change) must not fire an alert.
                state.no_face_streak += 1
                state.identity_mismatch_streak = 0
                if state.no_face_streak >= self.no_face_consecutive_frames:
                    violations.append(
                        self._to_dict(
                            DetectionResult(
                                violation_type="NO_FACE_DETECTED",
                                confidence=0.0,
                                severity="MEDIUM",
                                details="Face not clearly visible to the AI engine",
                                detected=True,
                            )
                        )
                    )
            elif matched_name is None:
                # A face is present but no reference embedding exists yet, so an
                # identity judgement is not possible. Leave the last verified
                # state untouched rather than reporting a false mismatch.
                pass
            elif best_similarity < self.face_verifier.threshold:
                state.identity_mismatch_streak += 1
                state.no_face_streak = 0
                state.identity_verified = False
                state.identity_confidence = float(best_similarity)
                if state.identity_mismatch_streak >= self.identity_mismatch_consecutive_frames:
                    violations.append(
                        self._to_dict(
                            DetectionResult(
                                violation_type="IDENTITY_MISMATCH",
                                confidence=round(max(0.0, min(1.0, 1.0 - best_similarity)), 3),
                                severity=self.identity_mismatch_severity,
                                details=(
                                    "Face does not match the registered student or profile photo "
                                    f"(best similarity: {best_similarity:.2f})"
                                ),
                                detected=True,
                            )
                        )
                    )
            else:
                state.identity_mismatch_streak = 0
                state.no_face_streak = 0
                state.identity_verified = True
                state.identity_confidence = float(best_similarity)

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

        if "NO_PERSON_DETECTED" in v_types or "IDENTITY_MISMATCH" in v_types:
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

    def analyze_audio(self, session_id: str, audio_data: bytes, sample_rate: int = 16000) -> List[dict]:
        results = self.noise_detector.analyze(audio_data, sample_rate)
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
