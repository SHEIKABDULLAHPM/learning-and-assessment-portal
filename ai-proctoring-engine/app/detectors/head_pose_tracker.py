import logging
import math
import cv2
import mediapipe as mp
import numpy as np
from typing import List, Tuple
from app.detectors.models import DetectionResult, SessionState

logger = logging.getLogger(__name__)

class HeadPoseTracker:
    # Frame thresholds
    _LOOK_AWAY_FRAMES = 20  # Increased slightly for better UX
    _EYE_CLOSED_FRAMES = 12 

    # Landmark indices
    _LEFT_EYE = [362, 385, 387, 263, 373, 380]
    _RIGHT_EYE = [33, 160, 158, 133, 153, 144]
    
    # 3D Model points for PnP (Nose, Chin, Left Eye, Right Eye, Left Mouth, Right Mouth)
    _MODEL_POINTS = np.array([
        (0.0, 0.0, 0.0),             # Nose tip
        (0.0, -330.0, -65.0),        # Chin
        (-225.0, 170.0, -135.0),     # Left eye left corner
        (225.0, 170.0, -135.0),      # Right eye right corner
        (-150.0, -150.0, -125.0),    # Left Mouth corner
        (150.0, -150.0, -125.0)      # Right mouth corner
    ])

    def __init__(self, pose_threshold: float = 20.0, eye_threshold: float = 0.20) -> None:
        self.pose_threshold = pose_threshold
        self.eye_threshold = eye_threshold
        self._face_mesh = mp.solutions.face_mesh.FaceMesh(
            static_image_mode=False,
            max_num_faces=1,
            refine_landmarks=True,
            min_detection_confidence=0.5,
            min_tracking_confidence=0.5,
        )

    def _get_ear(self, landmarks, eye_indices, w, h) -> float:
        pts = [(landmarks[i].x * w, landmarks[i].y * h) for i in eye_indices]
        # Vertical distances
        v1 = math.dist(pts[1], pts[5])
        v2 = math.dist(pts[2], pts[4])
        # Horizontal distance
        horiz = math.dist(pts[0], pts[3])
        return (v1 + v2) / (2.0 * horiz) if horiz > 0 else 0.3

    def _get_3d_pose(self, landmarks, w, h) -> Tuple[float, float]:
        """Calculates true Yaw and Pitch using SolvePnP."""
        # Map 2D landmarks from MediaPipe
        image_points = np.array([
            (landmarks[1].x * w, landmarks[1].y * h),     # Nose tip
            (landmarks[152].x * w, landmarks[152].y * h),   # Chin
            (landmarks[33].x * w, landmarks[33].y * h),     # Left eye
            (landmarks[263].x * w, landmarks[263].y * h),   # Right eye
            (landmarks[61].x * w, landmarks[61].y * h),     # Left mouth
            (landmarks[291].x * w, landmarks[291].y * h)    # Right mouth
        ], dtype="double")

        # Camera internals (Approximation)
        focal_length = w
        center = (w/2, h/2)
        cam_matrix = np.array([[focal_length, 0, center[0]], 
                               [0, focal_length, center[1]], 
                               [0, 0, 1]], dtype="double")
        
        dist_coeffs = np.zeros((4,1)) # Assuming no lens distortion
        
        success, rot_vec, trans_vec = cv2.solvePnP(
            self._MODEL_POINTS, image_points, cam_matrix, dist_coeffs, flags=cv2.SOLVEPNP_ITERATIVE
        )

        # Convert rotation vector to Euler angles
        rmat, _ = cv2.Rodrigues(rot_vec)
        angles, _, _, _, _, _ = cv2.decomposeProjectionMatrix(np.hstack((rmat, trans_vec)))
        
        pitch, yaw, _ = angles.flatten()
        return yaw, pitch

    def analyze(self, frame: np.ndarray, state: SessionState) -> List[DetectionResult]:
        results = []
        h, w = frame.shape[:2]
        
        # Performance: MediaPipe works on RGB
        rgb = cv2.cvtColor(frame, cv2.COLOR_BGR2RGB)
        out = self._face_mesh.process(rgb)

        if not out.multi_face_landmarks:
            state.eye_closed_frames = 0
            return results

        landmarks = out.multi_face_landmarks[0].landmark

        # 1. Precise Head Pose
        yaw, pitch = self._get_3d_pose(landmarks, w, h)
        
        if abs(yaw) > self.pose_threshold or abs(pitch) > self.pose_threshold:
            state.look_away_frames += 1
            if state.look_away_frames >= self._LOOK_AWAY_FRAMES:
                results.append(DetectionResult(
                    violation_type="LOOKING_AWAY",
                    confidence=0.9,
                    severity="MEDIUM",
                    details=f"Extended gaze deviation (Yaw: {yaw:.1f}, Pitch: {pitch:.1f})",
                    detected=True
                ))
        else:
            state.look_away_frames = 0

        # 2. Eye Tracking (EAR)
        left_ear = self._get_ear(landmarks, self._LEFT_EYE, w, h)
        right_ear = self._get_ear(landmarks, self._RIGHT_EYE, w, h)
        avg_ear = (left_ear + right_ear) / 2.0

        if avg_ear < self.eye_threshold:
            state.eye_closed_frames += 1
            if state.eye_closed_frames >= self._EYE_CLOSED_FRAMES:
                results.append(DetectionResult(
                    violation_type="EYES_CLOSED",
                    confidence=0.8,
                    severity="MEDIUM",
                    details="Eyes closed or candidate sleeping",
                    detected=True
                ))
        else:
            state.eye_closed_frames = 0

        return results