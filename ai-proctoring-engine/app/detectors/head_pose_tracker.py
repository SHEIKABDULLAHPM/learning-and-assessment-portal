import logging
import math
from typing import List, Optional, Tuple

import cv2
import mediapipe as mp
import numpy as np

from app.detectors.models import DetectionResult, SessionState

logger = logging.getLogger(__name__)


class HeadPoseTracker:
    # Default fallbacks if not provided in __init__. These match config.py so a
    # bare HeadPoseTracker() behaves identically to the configured pipeline.
    _DEFAULT_LOOK_AWAY_LIMIT = 15
    _DEFAULT_EYE_CLOSED_LIMIT = 6

    _LEFT_EYE = [362, 385, 387, 263, 373, 380]
    _RIGHT_EYE = [33, 160, 158, 133, 153, 144]

    _MODEL_POINTS = np.array(
        [
            (0.0, 0.0, 0.0),
            (0.0, -330.0, -65.0),
            (-225.0, 170.0, -135.0),
            (225.0, 170.0, -135.0),
            (-150.0, -150.0, -125.0),
            (150.0, -150.0, -125.0),
        ]
    )

    def __init__(
        self, 
        pose_threshold: float = 30.0, 
        eye_threshold: float = 0.25,
        look_away_limit: int = 15,
        eye_closed_limit: int = 6
    ) -> None:
        self.pose_threshold = pose_threshold
        self.eye_threshold = eye_threshold
        self.look_away_limit = look_away_limit
        self.eye_closed_limit = eye_closed_limit
        self._face_mesh = mp.solutions.face_mesh.FaceMesh(
            static_image_mode=False,
            max_num_faces=1,
            refine_landmarks=True,  # Better iris/eye tracking for EAR calculation
            min_detection_confidence=0.5,
            min_tracking_confidence=0.5,
        )
        self._cam_matrix_cache: dict[Tuple[int, int], np.ndarray] = {}
        self._dist_coeffs = np.zeros((4, 1), dtype="double")

    def _get_ear(self, landmarks, eye_indices, w, h) -> float:
        pts = [(landmarks[i].x * w, landmarks[i].y * h) for i in eye_indices]
        v1 = math.dist(pts[1], pts[5])
        v2 = math.dist(pts[2], pts[4])
        horiz = math.dist(pts[0], pts[3])
        return (v1 + v2) / (2.0 * horiz) if horiz > 0 else 0.3

    def _camera_matrix(self, w: int, h: int) -> np.ndarray:
        key = (w, h)
        matrix = self._cam_matrix_cache.get(key)
        if matrix is not None:
            return matrix

        focal_length = w
        center = (w / 2, h / 2)
        matrix = np.array(
            [[focal_length, 0, center[0]], [0, focal_length, center[1]], [0, 0, 1]],
            dtype="double",
        )
        self._cam_matrix_cache[key] = matrix
        return matrix

    def _get_3d_pose(self, landmarks, w, h) -> Optional[Tuple[float, float]]:
        image_points = np.array(
            [
                (landmarks[1].x * w, landmarks[1].y * h),
                (landmarks[152].x * w, landmarks[152].y * h),
                (landmarks[33].x * w, landmarks[33].y * h),
                (landmarks[263].x * w, landmarks[263].y * h),
                (landmarks[61].x * w, landmarks[61].y * h),
                (landmarks[291].x * w, landmarks[291].y * h),
            ],
            dtype="double",
        )

        success, rot_vec, trans_vec = cv2.solvePnP(
            self._MODEL_POINTS,
            image_points,
            self._camera_matrix(w, h),
            self._dist_coeffs,
            flags=cv2.SOLVEPNP_ITERATIVE,
        )
        if not success:
            return None

        rmat, _ = cv2.Rodrigues(rot_vec)
        # Decompose rotation matrix into physically meaningful Euler angles
        # Pitch: [-90, 90] (looking down to looking up)
        # Yaw: [-180, 180] (turning left to turning right)
        # Roll: [-90, 90] (head tilt)
        sin_pitch = -rmat[2][0]
        cos_pitch = math.sqrt(rmat[0][0] ** 2 + rmat[1][0] ** 2)
        if abs(cos_pitch) < 1e-6:
            return None
        pitch = math.degrees(math.atan2(sin_pitch, cos_pitch))
        yaw = math.degrees(math.atan2(rmat[2][1], rmat[2][2]))
        # Clamp gimbal-lock artifacts: exam students rarely turn heads
        # more than 90°; values outside this range are numerical artifacts.
        if abs(yaw) > 90:
            yaw = 0.0
        return float(yaw), float(pitch)

    def analyze(self, frame: np.ndarray, state: SessionState) -> List[DetectionResult]:
        results: List[DetectionResult] = []
        h, w = frame.shape[:2]

        rgb = cv2.cvtColor(frame, cv2.COLOR_BGR2RGB)
        out = self._face_mesh.process(rgb)

        if not out.multi_face_landmarks:
            state.eye_closed_frames = 0
            return results

        landmarks = out.multi_face_landmarks[0].landmark

        pose = self._get_3d_pose(landmarks, w, h)
        if pose is not None:
            yaw, pitch = pose
            if abs(yaw) > self.pose_threshold or abs(pitch) > self.pose_threshold:
                state.look_away_frames += 1
                if state.look_away_frames >= self.look_away_limit:
                    results.append(
                        DetectionResult(
                            violation_type="LOOKING_AWAY",
                            confidence=0.9,
                            severity="MEDIUM",
                            details=f"Extended gaze deviation (Yaw: {yaw:.1f}, Pitch: {pitch:.1f})",
                            detected=True,
                        )
                    )
            else:
                state.look_away_frames = 0

        left_ear = self._get_ear(landmarks, self._LEFT_EYE, w, h)
        right_ear = self._get_ear(landmarks, self._RIGHT_EYE, w, h)
        avg_ear = (left_ear + right_ear) / 2.0

        if avg_ear < self.eye_threshold:
            state.eye_closed_frames += 1
            if state.eye_closed_frames >= self.eye_closed_limit:
                results.append(
                    DetectionResult(
                        violation_type="EYES_CLOSED",
                        confidence=0.8,
                        severity="MEDIUM",
                        details="Eyes closed or candidate sleeping",
                        detected=True,
                    )
                )
        else:
            state.eye_closed_frames = 0

        return results
