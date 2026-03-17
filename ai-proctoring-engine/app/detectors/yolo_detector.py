"""
YOLOv8-based detector for person count and mobile-phone violations.
"""
import logging
from typing import List

import numpy as np

from app.detectors.models import DetectionResult

logger = logging.getLogger(__name__)


class YOLODetector:
    """Detects persons and mobile phones using YOLOv8.

    The YOLO model is loaded lazily on the first inference call so that
    the application starts quickly even when GPU/CPU resources are busy.
    """

    def __init__(self, confidence: float = 0.5) -> None:
        self.confidence = confidence
        self._model = None

    # ── Private ──────────────────────────────────────────────────

    def _load_model(self) -> None:
        if self._model is not None:
            return
        try:
            from ultralytics import YOLO
            self._model = YOLO("yolov8n.pt")
            logger.info("YOLOv8 model loaded successfully.")
        except Exception as exc:
            logger.error("Failed to load YOLOv8 model: %s", exc)
            raise

    # ── Public ───────────────────────────────────────────────────

    def detect(self, frame: np.ndarray) -> List[DetectionResult]:
        """Run inference on *frame* and return a list of violations found."""
        self._load_model()
        results: List[DetectionResult] = []

        try:
            detections = self._model(frame, conf=self.confidence, verbose=False)

            person_count = 0
            phone_detected = False

            for det in detections:
                for box in det.boxes:
                    cls_id = int(box.cls[0])
                    conf = float(box.conf[0])
                    class_name = self._model.names[cls_id]

                    if class_name == "person":
                        person_count += 1
                    elif class_name == "cell phone":
                        phone_detected = True
                        results.append(DetectionResult(
                            violation_type="MOBILE_PHONE_DETECTED",
                            confidence=conf,
                            details=f"Mobile phone detected with {conf:.1%} confidence",
                            detected=True,
                        ))

            if person_count > 1:
                results.append(DetectionResult(
                    violation_type="MULTIPLE_PERSON_DETECTED",
                    confidence=0.9,
                    details=f"{person_count} persons detected in frame",
                    detected=True,
                ))

            if person_count == 0:
                results.append(DetectionResult(
                    violation_type="NO_PERSON_DETECTED",
                    confidence=0.8,
                    details="No person detected in webcam frame",
                    detected=True,
                ))

        except Exception as exc:
            logger.error("YOLO detection error: %s", exc)

        return results
