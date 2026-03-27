<<<<<<< Updated upstream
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
=======
"""
Face-verification detector using DeepFace (Facenet model).

Compares a live webcam frame against a pre-registered reference
embedding using cosine similarity.
"""
import logging
import os
import tempfile
import urllib.request
from typing import Optional, Tuple

import numpy as np

import config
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

    def _weights_path(self) -> str:
        base_dir = os.environ.get("DEEPFACE_HOME", config.DEEPFACE_HOME)
        return os.path.join(base_dir, "weights", "facenet_weights.h5")

    def _ensure_weights(self, force: bool = False) -> None:
        weights_path = self._weights_path()
        weights_dir = os.path.dirname(weights_path)
        os.makedirs(weights_dir, exist_ok=True)

        if os.path.exists(weights_path) and not force:
            try:
                size = os.path.getsize(weights_path)
            except OSError:
                size = 0
            if size >= config.DEEPFACE_MIN_WEIGHT_BYTES:
                return
            logger.warning(
                "DeepFace weights file looks corrupted (size=%s bytes). Re-downloading.",
                size,
            )
            try:
                os.remove(weights_path)
            except OSError:
                logger.warning("Failed to delete corrupted weights file at %s", weights_path)
        elif os.path.exists(weights_path) and force:
            try:
                os.remove(weights_path)
            except OSError:
                logger.warning("Failed to delete weights file at %s before forced refresh", weights_path)

        url = config.DEEPFACE_FACENET_WEIGHTS_URL
        last_error: Optional[Exception] = None
        for attempt in range(1, 4):
            try:
                logger.info("Downloading DeepFace Facenet weights (attempt %s)...", attempt)
                with urllib.request.urlopen(url, timeout=60) as response:
                    with tempfile.NamedTemporaryFile(dir=weights_dir, delete=False) as tmp_file:
                        tmp_file.write(response.read())
                        tmp_path = tmp_file.name

                size = os.path.getsize(tmp_path)
                if size < config.DEEPFACE_MIN_WEIGHT_BYTES:
                    os.remove(tmp_path)
                    raise ValueError(f"Downloaded weights too small ({size} bytes).")

                os.replace(tmp_path, weights_path)
                logger.info("DeepFace weights stored at %s", weights_path)
                return
            except Exception as exc:
                last_error = exc
                logger.error("DeepFace weights download failed: %s", exc)

        raise RuntimeError(f"Failed to download DeepFace weights after retries: {last_error}")

    def _ensure_init(self) -> None:
        if self._deepface is not None:
            return
        try:
            os.environ.setdefault("DEEPFACE_HOME", config.DEEPFACE_HOME)
            self._ensure_weights()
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
            message = str(exc).lower()
            if "file signature not found" in message or "unexpected end of file" in message:
                logger.warning("DeepFace weights appear corrupted; refreshing and retrying once.")
                try:
                    self._ensure_weights(force=True)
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
                except Exception as retry_exc:
                    logger.error("Embedding extraction retry failed: %s", retry_exc)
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
>>>>>>> Stashed changes
