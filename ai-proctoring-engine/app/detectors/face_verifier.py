import logging
import numpy as np
from typing import Optional, Tuple
from deepface import DeepFace
from app.detectors.models import DetectionResult

logger = logging.getLogger(__name__)

class FaceVerifier:
    """Verifies student identity by comparing face embeddings using Facenet."""

    def __init__(self, threshold: float = 0.4) -> None:
        # For Facenet + Cosine Similarity, 0.4 is a standard strict threshold.
        # Similarity > 0.4 usually indicates the same person.
        self.threshold = threshold
        self._initialized = False
        self.model_name = "Facenet"
        self.detector_backend = "opencv" # Fast and reliable for real-time

    def _ensure_init(self) -> None:
        if self._initialized:
            return
        try:
            # Pre-load the model to GPU memory once
            DeepFace.build_model(self.model_name)
            self._initialized = True
            logger.info("DeepFace %s model ready on GPU.", self.model_name)
        except Exception as exc:
            logger.error("DeepFace Init Failed: %s", exc)
            raise

    def get_embedding_with_confidence(self, face_image: np.ndarray) -> Tuple[Optional[np.ndarray], Optional[float]]:
        self._ensure_init()
        if face_image is None or face_image.size == 0:
            return None, None

        try:
            # We use enforce_detection=False to prevent hard crashes if a face is blurry
            objs = DeepFace.represent(
                img_path=face_image,
                model_name=self.model_name,
                detector_backend=self.detector_backend,
                enforce_detection=False,
                align=True
            )
            
            if objs and len(objs) > 0:
                # DeepFace returns a list of results for each face found
                res = objs[0]
                embedding = np.array(res["embedding"])
                conf = res.get("face_confidence", 0.0)
                return embedding, conf
                
        except Exception as exc:
            logger.error("DeepFace representation error: %s", exc)
        return None, None

    def verify(self, frame: np.ndarray, reference_embedding: np.ndarray) -> DetectionResult:
        """Compares live frame against baseline using Cosine Similarity."""
        current_embedding, face_conf = self.get_embedding_with_confidence(frame)

        # 1. No face found in current frame
        if current_embedding is None or face_conf < 0.2:
            return DetectionResult(
                violation_type="NO_FACE_DETECTED",
                confidence=0.0,
                severity="MEDIUM",
                details="Face not clearly visible to the AI engine",
                detected=True
            )

        # 2. Compute Cosine Similarity
        # Formula: (A . B) / (||A|| * ||B||)
        dot_product = np.dot(reference_embedding, current_embedding)
        norm_ref = np.linalg.norm(reference_embedding)
        norm_curr = np.linalg.norm(current_embedding)
        
        similarity = float(dot_product / (norm_ref * norm_curr))

        # 3. Validation Logic
        if similarity < self.threshold:
            # Logic: If similarity is 0.2, mismatch confidence is 0.8
            mismatch_confidence = max(0, 1.0 - similarity)
            return DetectionResult(
                violation_type="FACE_MISMATCH",
                confidence=round(mismatch_confidence, 3),
                severity="HIGH",
                details=f"Face identity mismatch (Similarity Score: {similarity:.2f})",
                detected=True
            )

        return DetectionResult(detected=False)