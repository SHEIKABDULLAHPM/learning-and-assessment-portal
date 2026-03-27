"""
YOLO-based detector for person count and suspicious-object violations.
"""
<<<<<<< Updated upstream
import logging
from typing import List

import numpy as np

from app.detectors.models import DetectionResult

logger = logging.getLogger(__name__)


=======
import logging
import os
from typing import List

import numpy as np

from app.detectors.models import DetectionResult

logger = logging.getLogger(__name__)


>>>>>>> Stashed changes
class YOLODetector:
    """Detects persons and suspicious objects using a configurable YOLO model.

    The YOLO model is loaded lazily on the first inference call so that
    the application starts quickly even when GPU/CPU resources are busy.
    """

    def __init__(
        self,
        confidence: float = 0.5,
        model_name: str = "yolov8n.pt",
        device: str = "cpu",
        imgsz: int = 640,
    ) -> None:
        self.confidence = confidence
        self.model_name = model_name
        self.device = device
        self.imgsz = imgsz
        self._model = None
<<<<<<< Updated upstream
=======
        self._device = self._resolve_device()
>>>>>>> Stashed changes
        self._suspicious_objects = {
            "book": ("BOOK_DETECTED", "MEDIUM", "Book or notes-like object detected"),
            "laptop": ("SECOND_DEVICE_DETECTED", "HIGH", "Additional electronic device detected"),
            "tablet": ("SECOND_DEVICE_DETECTED", "HIGH", "Tablet device detected"),
<<<<<<< Updated upstream
            "tv": ("SUSPICIOUS_OBJECT_DETECTED", "LOW", "Large display object detected in environment"),
        }

    # ── Private ──────────────────────────────────────────────────

=======
            "tv": ("SUSPICIOUS_OBJECT_DETECTED", "LOW", "Large display object detected in environment"),
        }

    def _resolve_device(self) -> str:
        env_device = os.getenv("YOLO_DEVICE")
        if env_device:
            return env_device
        try:
            import torch
            if torch.cuda.is_available():
                return "cuda:0"
        except Exception:
            pass
        return "cpu"

    # ── Private ──────────────────────────────────────────────────

>>>>>>> Stashed changes
    def _load_model(self) -> None:
        if self._model is not None:
            return
        try:
            from ultralytics import YOLO
<<<<<<< Updated upstream
            self._model = YOLO(self.model_name)
            logger.info(
                "YOLO model loaded successfully: model=%s device=%s imgsz=%s",
                self.model_name,
                self.device,
                self.imgsz,
            )
=======
            self._model = YOLO("yolov8n.pt")
            logger.info("YOLOv8 model loaded successfully on device=%s.", self._device)
>>>>>>> Stashed changes
        except Exception as exc:
            logger.error("Failed to load YOLO model '%s': %s", self.model_name, exc)
            raise

    # ── Public ───────────────────────────────────────────────────

    def detect(self, frame: np.ndarray) -> List[DetectionResult]:
        """Run inference on *frame* and return a list of violations found."""
        self._load_model()
        results: List[DetectionResult] = []

        try:
<<<<<<< Updated upstream
            detections = self._model(
                frame,
                conf=self.confidence,
                imgsz=self.imgsz,
                device=self.device,
                verbose=False,
            )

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
                            severity="HIGH",
                            details=f"Mobile phone detected with {conf:.1%} confidence",
                            detected=True,
                        ))
                    elif class_name in self._suspicious_objects:
                        violation_type, severity, message = self._suspicious_objects[class_name]
                        results.append(DetectionResult(
                            violation_type=violation_type,
                            confidence=conf,
                            severity=severity,
                            details=f"{message} ({class_name}, confidence {conf:.1%})",
                            detected=True,
                        ))

            if person_count > 1:
                results.append(DetectionResult(
                    violation_type="MULTIPLE_PERSON_DETECTED",
                    confidence=0.9,
                    severity="CRITICAL",
                    details=f"{person_count} persons detected in frame",
                    detected=True,
                ))

            if person_count == 0:
                results.append(DetectionResult(
                    violation_type="NO_PERSON_DETECTED",
                    confidence=0.8,
                    severity="HIGH",
                    details="No person detected in webcam frame",
                    detected=True,
                ))

        except Exception as exc:
            logger.error("YOLO detection error: %s", exc)

        return results
=======
            detections = self._model(frame, conf=self.confidence, verbose=False, device=self._device)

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
                            severity="HIGH",
                            details=f"Mobile phone detected with {conf:.1%} confidence",
                            detected=True,
                        ))
                    elif class_name in self._suspicious_objects:
                        violation_type, severity, message = self._suspicious_objects[class_name]
                        results.append(DetectionResult(
                            violation_type=violation_type,
                            confidence=conf,
                            severity=severity,
                            details=f"{message} ({class_name}, confidence {conf:.1%})",
                            detected=True,
                        ))

            if person_count > 1:
                results.append(DetectionResult(
                    violation_type="MULTIPLE_PERSON_DETECTED",
                    confidence=0.9,
                    severity="CRITICAL",
                    details=f"{person_count} persons detected in frame",
                    detected=True,
                ))

            if person_count == 0:
                results.append(DetectionResult(
                    violation_type="NO_PERSON_DETECTED",
                    confidence=0.8,
                    severity="HIGH",
                    details="No person detected in webcam frame",
                    detected=True,
                ))

        except Exception as exc:
            logger.error("YOLO detection error: %s", exc)

        return results
>>>>>>> Stashed changes
