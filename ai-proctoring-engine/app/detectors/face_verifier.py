import logging
import os
import threading
from typing import Optional, Tuple

import cv2
import numpy as np
from deepface import DeepFace

import config
from app.detectors.models import DetectionResult

logger = logging.getLogger(__name__)

# Minimum face detection confidence for a valid registration / verification frame.
# Frames below this confidence are treated as "no face detected".
# Kept low (0.05) so faces at long/medium distance are still accepted as present;
# the stricter identity-match threshold (FACE_MATCH_THRESHOLD) independently gates
# whether the detected face actually matches the registered student.
_MIN_FACE_CONFIDENCE = float(
    os.environ.get("MIN_FACE_CONFIDENCE", "0.05")
)


class FaceVerifier:
    """Verifies student identity by comparing face embeddings using Facenet."""

    def __init__(self, threshold: float = 0.45) -> None:
        self.threshold = threshold
        self._initialized = False
        self._init_lock = threading.Lock()
        self.model_name = config.FACE_MODEL_NAME
        self.detector_backend = config.FACE_DETECTOR_BACKEND
        self.fallback_backend = config.FACE_DETECTOR_FALLBACK_BACKEND
        self.retry_enhance = config.FACE_DETECTION_RETRY_ENHANCE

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

    @staticmethod
    def _enhance_contrast(face_image: np.ndarray) -> np.ndarray:
        """CLAHE contrast stretch that helps faces in dim / backlit conditions.

        Operates on the Lightness channel of the LAB space so color is preserved.
        """
        try:
            lab = cv2.cvtColor(face_image, cv2.COLOR_BGR2LAB)
            l_channel, a_channel, b_channel = cv2.split(lab)
            clahe = cv2.createCLAHE(clipLimit=2.5, tileGridSize=(8, 8))
            l_channel = clahe.apply(l_channel)
            return cv2.cvtColor(
                cv2.merge([l_channel, a_channel, b_channel]), cv2.COLOR_LAB2BGR
            )
        except Exception as exc:
            logger.debug("CLAHE enhancement failed: %s", exc)
            return face_image

    @staticmethod
    def _upscale_frame(face_image: np.ndarray, min_dim: int = 640, max_dim: int = 1280) -> np.ndarray:
        """Upscale small / distant faces so the embedding model sees enough pixels."""
        try:
            h, w = face_image.shape[:2]
            smallest = min(h, w)
            if smallest >= min_dim:
                return face_image
            factor = min(float(min_dim) / float(smallest), float(max_dim) / float(min(h, w)))
            if factor <= 1.0:
                return face_image
            return cv2.resize(
                face_image, (max(1, int(w * factor)), max(1, int(h * factor))),
                interpolation=cv2.INTER_CUBIC,
            )
        except Exception as exc:
            logger.debug("Upscale failed: %s", exc)
            return face_image

    def _represent(self, face_image: np.ndarray, backend: str) -> Optional[Tuple[np.ndarray, float]]:
        """Run DeepFace.represent with a specific backend, filtering low confidence."""
        try:
            objs = DeepFace.represent(
                img_path=face_image,
                model_name=self.model_name,
                detector_backend=backend,
                enforce_detection=False,
                align=True,
            )
            if not objs:
                return None

            res = objs[0]
            embedding = np.array(res.get("embedding"), dtype=np.float32)
            if embedding.size == 0:
                return None

            norm = float(np.linalg.norm(embedding))
            if norm > 0:
                embedding = embedding / norm

            conf = float(res.get("face_confidence", 0.0) or 0.0)
            if conf < _MIN_FACE_CONFIDENCE:
                return None
            return embedding, conf
        except Exception as exc:
            logger.debug("DeepFace represent (%s) error: %s", backend, exc)
            return None

    def get_embedding_with_confidence(self, face_image: np.ndarray) -> Tuple[Optional[np.ndarray], Optional[float]]:
        self._ensure_init()
        if face_image is None or face_image.size == 0:
            return None, None

        # 1) Primary detector (mediapipe): most robust for most conditions.
        result = self._represent(face_image, self.detector_backend)
        if result is not None:
            return result

        # 2) Secondary detector (opencv): catches faces mediapipe misses.
        if self.fallback_backend and self.fallback_backend != self.detector_backend:
            result = self._represent(face_image, self.fallback_backend)
            if result is not None:
                return result

        # 3) Recovery passes for dim lighting / distant faces — only reached when
        #    the frame would otherwise be a false "no face detected".
        if self.retry_enhance:
            enhanced = self._enhance_contrast(face_image)
            result = self._represent(enhanced, self.detector_backend)
            if result is not None:
                return result

            upscaled = self._upscale_frame(face_image)
            result = self._represent(upscaled, self.detector_backend)
            if result is not None:
                return result

            enhanced_upscaled = self._upscale_frame(enhanced)
            result = self._represent(enhanced_upscaled, self.detector_backend)
            if result is not None:
                return result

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

    def verify_multi(
        self,
        frame: np.ndarray,
        references: list,
    ):
        """Verify *frame* against one or more reference embeddings.

        ``references`` is a list of ``(name, embedding)`` tuples. The detected
        face is compared against every reference and the best (highest) cosine
        similarity is returned, so identity holds if the current face matches ANY
        of the registered references (the registered capture and the profile
        photo both describe the same student).

        Returns ``(best_name, best_similarity, face_confidence)``. When no face
        is detectable, returns ``(None, None, None)``.
        """
        current_embedding, face_conf = self.get_embedding_with_confidence(frame)
        if current_embedding is None or (face_conf or 0.0) < _MIN_FACE_CONFIDENCE:
            return None, None, None

        best_name = None
        best_similarity = -1.0
        for name, reference in references or []:
            if reference is None or getattr(reference, "size", 0) == 0:
                continue
            reference = np.asarray(reference, dtype=np.float32)
            if (
                reference.ndim != 1
                or current_embedding.ndim != 1
                or reference.shape != current_embedding.shape
            ):
                continue
            ref_norm = float(np.linalg.norm(reference))
            if ref_norm <= 0:
                continue
            reference = reference / ref_norm
            similarity = float(np.dot(reference, current_embedding))
            if similarity > best_similarity:
                best_similarity = similarity
                best_name = name

        if best_similarity < 0.0:
            # No usable reference embedding was available, so no identity judgement
            # can be made for this frame (NOT a "no match" verdict).
            return None, None, face_conf
        # best_name/best_similarity are returned even when the match is BELOW the
        # threshold: the caller decides mismatch vs. pass. This is deliberate so a
        # single-reference failure is never silently swallowed as "no reference".
        return best_name, best_similarity, face_conf
