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
        h, w = frame.shape[:2]
        frame_area = w * h
        min_person_area = frame_area * 0.10
        person_boxes = []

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
                    x1, y1, x2, y2 = box.xyxy[0].cpu().tolist()
                    box_area = (x2 - x1) * (y2 - y1)

                    if class_name == "person":
                        if box_area >= min_person_area:
                            person_boxes.append((x1, y1, x2, y2))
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

            person_count = len(person_boxes)
            if person_count > 1:
                largest = sorted(person_boxes, key=lambda b: (b[2]-b[0])*(b[3]-b[1]), reverse=True)
                significant = sum(1 for b in largest[:2] if (b[2]-b[0])*(b[3]-b[1]) >= frame_area * 0.25)
                if significant >= 2:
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
