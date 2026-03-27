<<<<<<< Updated upstream
"""
Head-pose estimation and eye-blink / gaze tracking via MediaPipe Face Mesh.
"""
import logging
import math
from typing import List

import cv2
import mediapipe as mp
import numpy as np

from app.detectors.models import DetectionResult, SessionState

logger = logging.getLogger(__name__)


class HeadPoseTracker:
    """Tracks head orientation and eye-aspect-ratio using MediaPipe Face Mesh.

    Violations reported:
    - ``LOOKING_AWAY``  – yaw or pitch exceeds *pose_threshold* degrees for
                          more than ``_LOOK_AWAY_FRAMES`` consecutive frames.
    - ``EYES_CLOSED``   – average Eye Aspect Ratio (EAR) stays below
                          *eye_threshold* for more than ``_EYE_CLOSED_FRAMES``.
    """

    # Minimum consecutive frames required before a violation is raised
    _LOOK_AWAY_FRAMES = 15
    _EYE_CLOSED_FRAMES = 10

    # MediaPipe landmark indices for EAR calculation
    _LEFT_EYE = [362, 385, 387, 263, 373, 380]
    _RIGHT_EYE = [33, 160, 158, 133, 153, 144]

    def __init__(
        self,
        pose_threshold: float = 25.0,
        eye_threshold: float = 0.22,
    ) -> None:
        self.pose_threshold = pose_threshold
        self.eye_threshold = eye_threshold
        self._face_mesh = mp.solutions.face_mesh.FaceMesh(
            static_image_mode=False,
            max_num_faces=1,
            refine_landmarks=True,
            min_detection_confidence=0.5,
            min_tracking_confidence=0.5,
        )

    # ── Private helpers ───────────────────────────────────────────

    @staticmethod
    def _eye_aspect_ratio(landmarks, eye_indices: list, width: int, height: int) -> float:
        """Return the Eye Aspect Ratio (EAR) for the given landmark indices."""
        pts = [
            (int(landmarks[i].x * width), int(landmarks[i].y * height))
            for i in eye_indices
        ]
        vertical1 = math.dist(pts[1], pts[5])
        vertical2 = math.dist(pts[2], pts[4])
        horizontal = math.dist(pts[0], pts[3])
        if horizontal == 0:
            return 0.3  # Default to "open" when measurement is degenerate
        return (vertical1 + vertical2) / (2.0 * horizontal)

    @staticmethod
    def _estimate_head_pose(landmarks, width: int, height: int):
        """Return (yaw_degrees, pitch_degrees) from key facial landmarks."""
        nose = landmarks[1]
        left_ear = landmarks[234]
        right_ear = landmarks[454]
        forehead = landmarks[10]
        chin = landmarks[152]

        nose_x = nose.x * width
        nose_y = nose.y * height
        left_x = left_ear.x * width
        right_x = right_ear.x * width
        fore_y = forehead.y * height
        chin_y = chin.y * height

        face_width = right_x - left_x
        if face_width == 0:
            return 0.0, 0.0

        # Yaw: nasal deviation from the horizontal midpoint × 45°
        center_x = (left_x + right_x) / 2.0
        yaw = ((nose_x - center_x) / (face_width / 2.0)) * 45.0

        # Pitch: vertical nose offset from face centroid × 45°
        face_height = chin_y - fore_y
        if face_height == 0:
            return yaw, 0.0
        center_y = (fore_y + chin_y) / 2.0
        pitch = ((nose_y - center_y) / (face_height / 2.0)) * 45.0

        return yaw, pitch

    # ── Public ───────────────────────────────────────────────────

    def analyze(
        self,
        frame: np.ndarray,
        session_state: SessionState,
    ) -> List[DetectionResult]:
        """Analyse *frame* and mutate *session_state* counters accordingly."""
        results: List[DetectionResult] = []
        height, width = frame.shape[:2]

        rgb_frame = cv2.cvtColor(frame, cv2.COLOR_BGR2RGB)
        mesh_output = self._face_mesh.process(rgb_frame)

        if not mesh_output.multi_face_landmarks:
            session_state.eye_closed_frames = 0
            return results

        landmarks = mesh_output.multi_face_landmarks[0].landmark

        # ── Head pose check ───────────────────────────────────────
        yaw, pitch = self._estimate_head_pose(landmarks, width, height)
        if abs(yaw) > self.pose_threshold or abs(pitch) > self.pose_threshold:
            session_state.look_away_frames += 1
            if session_state.look_away_frames >= self._LOOK_AWAY_FRAMES:
                direction = self._look_direction(yaw, pitch)
                results.append(DetectionResult(
                    violation_type="LOOKING_AWAY",
                    confidence=round(min(abs(yaw), abs(pitch)) / 45.0, 3),
                    severity="MEDIUM",
                    details=f"Student looking {direction} (yaw: {yaw:.1f}°, pitch: {pitch:.1f}°)",
                    detected=True,
                ))
                session_state.look_away_frames = 0
        else:
            session_state.look_away_frames = 0

        # ── Eye-closed check ──────────────────────────────────────
        left_ear = self._eye_aspect_ratio(landmarks, self._LEFT_EYE, width, height)
        right_ear = self._eye_aspect_ratio(landmarks, self._RIGHT_EYE, width, height)
        avg_ear = (left_ear + right_ear) / 2.0

        if avg_ear < self.eye_threshold:
            session_state.eye_closed_frames += 1
            if session_state.eye_closed_frames >= self._EYE_CLOSED_FRAMES:
                results.append(DetectionResult(
                    violation_type="EYES_CLOSED",
                    confidence=0.85,
                    severity="MEDIUM",
                    details=f"Eyes closed for extended period (EAR: {avg_ear:.3f})",
                    detected=True,
                ))
                session_state.eye_closed_frames = 0
        else:
            session_state.eye_closed_frames = 0

        return results

    def _look_direction(self, yaw: float, pitch: float) -> str:
        if yaw > self.pose_threshold:
            return "right"
        if yaw < -self.pose_threshold:
            return "left"
        if pitch > self.pose_threshold:
            return "down"
        return "up"
=======
"""
Head-pose estimation and eye-blink / gaze tracking via MediaPipe Face Mesh.
"""
import logging
import math
from typing import List

import cv2
import mediapipe as mp
import numpy as np

from app.detectors.models import DetectionResult, SessionState

logger = logging.getLogger(__name__)


class HeadPoseTracker:
    """Tracks head orientation and eye-aspect-ratio using MediaPipe Face Mesh.

    Violations reported:
    - ``LOOKING_AWAY``  – yaw or pitch exceeds *pose_threshold* degrees for
                          more than ``_LOOK_AWAY_FRAMES`` consecutive frames.
    - ``EYES_CLOSED``   – average Eye Aspect Ratio (EAR) stays below
                          *eye_threshold* for more than ``_EYE_CLOSED_FRAMES``.
    """

    # Minimum consecutive frames required before a violation is raised
    _LOOK_AWAY_FRAMES = 15
    _EYE_CLOSED_FRAMES = 10

    # MediaPipe landmark indices for EAR calculation
    _LEFT_EYE = [362, 385, 387, 263, 373, 380]
    _RIGHT_EYE = [33, 160, 158, 133, 153, 144]

    def __init__(
        self,
        pose_threshold: float = 25.0,
        eye_threshold: float = 0.22,
    ) -> None:
        self.pose_threshold = pose_threshold
        self.eye_threshold = eye_threshold
        self._face_mesh = mp.solutions.face_mesh.FaceMesh(
            static_image_mode=False,
            max_num_faces=1,
            refine_landmarks=True,
            min_detection_confidence=0.5,
            min_tracking_confidence=0.5,
        )

    # ── Private helpers ───────────────────────────────────────────

    @staticmethod
    def _eye_aspect_ratio(landmarks, eye_indices: list, width: int, height: int) -> float:
        """Return the Eye Aspect Ratio (EAR) for the given landmark indices."""
        pts = [
            (int(landmarks[i].x * width), int(landmarks[i].y * height))
            for i in eye_indices
        ]
        vertical1 = math.dist(pts[1], pts[5])
        vertical2 = math.dist(pts[2], pts[4])
        horizontal = math.dist(pts[0], pts[3])
        if horizontal == 0:
            return 0.3  # Default to "open" when measurement is degenerate
        return (vertical1 + vertical2) / (2.0 * horizontal)

    @staticmethod
    def _estimate_head_pose(landmarks, width: int, height: int):
        """Return (yaw_degrees, pitch_degrees) from key facial landmarks."""
        nose = landmarks[1]
        left_ear = landmarks[234]
        right_ear = landmarks[454]
        forehead = landmarks[10]
        chin = landmarks[152]

        nose_x = nose.x * width
        nose_y = nose.y * height
        left_x = left_ear.x * width
        right_x = right_ear.x * width
        fore_y = forehead.y * height
        chin_y = chin.y * height

        face_width = right_x - left_x
        if face_width == 0:
            return 0.0, 0.0

        # Yaw: nasal deviation from the horizontal midpoint × 45°
        center_x = (left_x + right_x) / 2.0
        yaw = ((nose_x - center_x) / (face_width / 2.0)) * 45.0

        # Pitch: vertical nose offset from face centroid × 45°
        face_height = chin_y - fore_y
        if face_height == 0:
            return yaw, 0.0
        center_y = (fore_y + chin_y) / 2.0
        pitch = ((nose_y - center_y) / (face_height / 2.0)) * 45.0

        return yaw, pitch

    # ── Public ───────────────────────────────────────────────────

    def analyze(
        self,
        frame: np.ndarray,
        session_state: SessionState,
    ) -> List[DetectionResult]:
        """Analyse *frame* and mutate *session_state* counters accordingly."""
        results: List[DetectionResult] = []
        height, width = frame.shape[:2]

        rgb_frame = cv2.cvtColor(frame, cv2.COLOR_BGR2RGB)
        mesh_output = self._face_mesh.process(rgb_frame)

        if not mesh_output.multi_face_landmarks:
            session_state.eye_closed_frames = 0
            return results

        landmarks = mesh_output.multi_face_landmarks[0].landmark

        # ── Head pose check ───────────────────────────────────────
        yaw, pitch = self._estimate_head_pose(landmarks, width, height)
        if abs(yaw) > self.pose_threshold or abs(pitch) > self.pose_threshold:
            session_state.look_away_frames += 1
            if session_state.look_away_frames >= self._LOOK_AWAY_FRAMES:
                direction = self._look_direction(yaw, pitch)
                results.append(DetectionResult(
                    violation_type="LOOKING_AWAY",
                    confidence=round(min(abs(yaw), abs(pitch)) / 45.0, 3),
                    severity="MEDIUM",
                    details=f"Student looking {direction} (yaw: {yaw:.1f}°, pitch: {pitch:.1f}°)",
                    detected=True,
                ))
                session_state.look_away_frames = 0
        else:
            session_state.look_away_frames = 0

        # ── Eye-closed check ──────────────────────────────────────
        left_ear = self._eye_aspect_ratio(landmarks, self._LEFT_EYE, width, height)
        right_ear = self._eye_aspect_ratio(landmarks, self._RIGHT_EYE, width, height)
        avg_ear = (left_ear + right_ear) / 2.0

        if avg_ear < self.eye_threshold:
            session_state.eye_closed_frames += 1
            if session_state.eye_closed_frames >= self._EYE_CLOSED_FRAMES:
                results.append(DetectionResult(
                    violation_type="EYES_CLOSED",
                    confidence=0.85,
                    severity="MEDIUM",
                    details=f"Eyes closed for extended period (EAR: {avg_ear:.3f})",
                    detected=True,
                ))
                session_state.eye_closed_frames = 0
        else:
            session_state.eye_closed_frames = 0

        return results

    def _look_direction(self, yaw: float, pitch: float) -> str:
        if yaw > self.pose_threshold:
            return "right"
        if yaw < -self.pose_threshold:
            return "left"
        if pitch > self.pose_threshold:
            return "down"
        return "up"
>>>>>>> Stashed changes
