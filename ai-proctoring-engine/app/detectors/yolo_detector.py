import logging
from typing import List, Tuple

import numpy as np
import torch
from ultralytics import YOLO

import config
from app.detectors.models import DetectionResult

logger = logging.getLogger(__name__)


class YOLODetector:
    def __init__(
        self,
        confidence: float = 0.4,
        model_name: str = "yolov8n.pt",
        imgsz: int = 640,
        device: str = "auto",
    ) -> None:
        self.confidence = confidence
        self.model_name = model_name
        self.imgsz = imgsz
        self.device = self._resolve_device(device)
        self._use_fp16 = bool(config.YOLO_USE_FP16 and self.device != "cpu")

        if self.device != "cpu":
            torch.backends.cudnn.benchmark = True

        self._model = None

        self._suspicious_objects = {
            "cell phone": ("MOBILE_PHONE_DETECTED", "CRITICAL", "Mobile device identified"),
            "book": ("UNAUTHORIZED_MATERIAL_DETECTED", "LOW", "Reference material in view"),
            "remote": ("UNAUTHORIZED_DEVICE_DETECTED", "MEDIUM", "Remote control detected"),
        }

    @staticmethod
    def _resolve_device(device: str) -> str:
        if device and device not in {"auto", ""}:
            return device
        if torch.cuda.is_available():
            return "cuda:0"
        return "cpu"

    def _load_model(self) -> None:
        if self._model is not None:
            return
        try:
            self._model = YOLO(self.model_name)
            try:
                # Fusing helps reduce latency on repeated inference.
                self._model.fuse()
            except Exception:
                logger.debug("YOLO fuse not applied; continuing with unfused model")
            logger.info("YOLO loaded on %s using model %s", self.device, self.model_name)
        except Exception as exc:
            logger.error("Failed to load YOLO model: %s", exc)
            raise

    def is_loaded(self) -> bool:
        return self._model is not None

    def ensure_loaded(self) -> None:
        self._load_model()

    def detect(self, frame: np.ndarray) -> Tuple[List[DetectionResult], int]:
        self._load_model()
        results: List[DetectionResult] = []
        person_count = 0

        try:
            with torch.inference_mode():
                detections = self._model.predict(
                    frame,
                    conf=self.confidence,
                    verbose=False,
                    device=self.device,
                    imgsz=self.imgsz,
                    half=self._use_fp16,
                )

            for det in detections:
                for box in det.boxes:
                    cls_id = int(box.cls[0])
                    conf = float(box.conf[0])
                    class_name = self._model.names[cls_id]

                    if class_name == "person":
                        person_count += 1
                        continue

                    if class_name in self._suspicious_objects:
                        v_type, sev, msg = self._suspicious_objects[class_name]
                        results.append(
                            DetectionResult(
                                violation_type=v_type,
                                confidence=conf,
                                severity=sev,
                                details=f"{msg} (conf: {conf:.1%})",
                                detected=True,
                            )
                        )

            if person_count > 1:
                results.append(
                    DetectionResult(
                        violation_type="MULTIPLE_PERSON_DETECTED",
                        confidence=0.95,
                        severity="CRITICAL",
                        details=f"Security alert: {person_count} people detected in room",
                        detected=True,
                    )
                )

        except Exception as exc:
            logger.error("YOLO inference error: %s", exc)

        return results, person_count
