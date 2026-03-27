"""
Face-verification detector using DeepFace (Facenet model).

Compares a live webcam frame against a pre-registered reference
embedding using cosine similarity.
"""
import logging
from typing import Optional, Tuple

import numpy as np

from app.detectors.models import DetectionResult

logger = logging.getLogger(__name__)


class FaceVerifier:
    """Verifies student identity by comparing face embeddings.

    DeepFace is also loaded lazily to keep startup time low.
    """

    def __init__(self, threshold: float = 0.6) -> None:
        self.threshold = threshold
        self._deepface = None

    # ── Private ──────────────────────────────────────────────────

    def _ensure_init(self) -> None:
        if self._deepface is not None:
            return
        try:
            from deepface import DeepFace
            self._deepface = DeepFace
            logger.info("DeepFace initialized successfully.")
        except Exception as exc:
            logger.error("Failed to initialize DeepFace: %s", exc)
            raise

    # ── Public ───────────────────────────────────────────────────

    def get_embedding(self, face_image: np.ndarray) -> Optional[np.ndarray]:
        """Return a Facenet embedding vector for the largest face in *face_image*."""
        embedding, _ = self.get_embedding_with_confidence(face_image)
        return embedding

    def get_embedding_with_confidence(self, face_image: np.ndarray) -> Tuple[Optional[np.ndarray], Optional[float]]:
        """Return a Facenet embedding and model confidence for *face_image*."""
        self._ensure_init()
        try:
            embeddings = self._deepface.represent(
                face_image,
                model_name="Facenet",
                enforce_detection=False,
            )
            if embeddings:
                first = embeddings[0]
                confidence = first.get("face_confidence")
                if isinstance(confidence, (int, float)) and confidence > 1:
                    confidence = confidence / 100.0
                return np.array(first["embedding"]), confidence
        except Exception as exc:
            logger.error("Embedding extraction error: %s", exc)
        return None, None

    def verify(
        self,
        frame: np.ndarray,
        reference_embedding: np.ndarray,
    ) -> DetectionResult:
        """Compare *frame* against *reference_embedding*.

        Returns a ``DetectionResult`` with ``detected=True`` when the
        face either cannot be found or does not match the reference.
        """
        self._ensure_init()
        try:
            current_embedding = self.get_embedding(frame)
            if current_embedding is None:
                return DetectionResult(
                    violation_type="NO_FACE_DETECTED",
                    confidence=0.8,
                    severity="HIGH",
                    details="Could not detect a face for identity verification",
                    detected=True,
                )

            # Cosine similarity – closer to 1.0 means the same person
            similarity = float(
                np.dot(reference_embedding, current_embedding)
                / (np.linalg.norm(reference_embedding) * np.linalg.norm(current_embedding))
            )

            if similarity < self.threshold:
                return DetectionResult(
                    violation_type="FACE_NOT_MATCHED",
                    confidence=round(1.0 - similarity, 3),
                    severity="HIGH",
                    details=f"Face mismatch detected (similarity: {similarity:.2f})",
                    detected=True,
                )

        except Exception as exc:
            logger.error("Face verification error: %s", exc)

        return DetectionResult(detected=False)
