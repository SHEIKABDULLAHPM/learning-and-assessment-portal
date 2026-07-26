import logging
import os
import threading
from typing import Optional, Tuple

import numpy as np
from deepface import DeepFace

import config
from app.detectors.models import DetectionResult

logger = logging.getLogger(__name__)

# Minimum face detection confidence for a valid registration / verification frame.
# Frames below this confidence are treated as "no face detected".
_MIN_FACE_CONFIDENCE = float(
    os.environ.get("MIN_FACE_CONFIDENCE", "0.35")
)


class FaceVerifier:
    """Verifies student identity by comparing face embeddings using Facenet."""

    def __init__(self, threshold: float = 0.4) -> None:
        self.threshold = threshold
        self._initialized = False
        self._init_lock = threading.Lock()
        self.model_name = config.FACE_MODEL_NAME
        self.detector_backend = config.FACE_DETECTOR_BACKEND

    def _ensure_init(self) -> None:
        if self._initialized:
            return
        with self._init_lock:
            if self._initialized:
                return
            try:
                DeepFace.build_model(self.model_name)
                self._initialized = True
                logger.info("DeepFace %s model ready.", self.model_name)
            except Exception as exc:
                logger.error("DeepFace init failed: %s", exc)
                raise

    def ensure_ready(self) -> None:
        self._ensure_init()

    def is_ready(self) -> bool:
        return self._initialized

    def get_embedding_with_confidence(self, face_image: np.ndarray) -> Tuple[Optional[np.ndarray], Optional[float]]:
        self._ensure_init()
        if face_image is None or face_image.size == 0:
            return None, None

        try:
            objs = DeepFace.represent(
                img_path=face_image,
                model_name=self.model_name,
                detector_backend=self.detector_backend,
                enforce_detection=False,
                align=True,
            )
            if not objs:
                return None, None

            res = objs[0]
            embedding = np.array(res.get("embedding"), dtype=np.float32)
            if embedding.size == 0:
                return None, None

            norm = float(np.linalg.norm(embedding))
            if norm > 0:
                embedding = embedding / norm

            conf = float(res.get("face_confidence", 0.0) or 0.0)
            return embedding, conf

        except Exception as exc:
            logger.error("DeepFace representation error: %s", exc)
            return None, None

    def verify(self, frame: np.ndarray, reference_embedding: np.ndarray) -> DetectionResult:
        current_embedding, face_conf = self.get_embedding_with_confidence(frame)

        if current_embedding is None or (face_conf or 0.0) < _MIN_FACE_CONFIDENCE:
            return DetectionResult(
                violation_type="NO_FACE_DETECTED",
                confidence=0.0,
                severity="MEDIUM",
                details="Face not clearly visible to the AI engine",
                detected=True,
            )

        if reference_embedding is None or reference_embedding.size == 0:
            return DetectionResult(detected=False)

        reference = np.asarray(reference_embedding, dtype=np.float32)
        if reference.ndim != 1 or current_embedding.ndim != 1 or reference.shape != current_embedding.shape:
            return DetectionResult(
                violation_type="FACE_MISMATCH",
                confidence=0.5,
                severity="HIGH",
                details="Face embedding dimensions are inconsistent",
                detected=True,
            )

        ref_norm = float(np.linalg.norm(reference))
        if ref_norm > 0:
            reference = reference / ref_norm

        similarity = float(np.dot(reference, current_embedding))

        if similarity < self.threshold:
            mismatch_confidence = max(0.0, min(1.0, 1.0 - similarity))
            return DetectionResult(
                violation_type="FACE_MISMATCH",
                confidence=round(mismatch_confidence, 3),
                severity="HIGH",
                details=f"Face identity mismatch (Similarity Score: {similarity:.2f})",
                detected=True,
            )

        return DetectionResult(detected=False)
