import logging
import torch
from typing import List
import numpy as np
from ultralytics import YOLO
from app.detectors.models import DetectionResult

logger = logging.getLogger(__name__)

class YOLODetector:
    def __init__(
        self,
        confidence: float = 0.4,       # Lowered to catch small phones/books
        model_name: str = "yolo26x.pt", 
        imgsz: int = 640,
    ) -> None:
        self.confidence = confidence
        self.model_name = model_name
        self.imgsz = imgsz
        
        # Hardware Setup
        self.device = "cuda:0" if torch.cuda.is_available() else "cpu"
        if self.device == "cuda:0":
            torch.backends.cudnn.benchmark = True # Optimized for fixed input sizes like imgsz=640
            
        self._model = None
        
        # Buffers for temporal smoothing (prevents false positives on single-frame glitches)
        self.person_miss_buffer = 0
        self.MISS_THRESHOLD = 5 # Number of frames to wait before flagging "No Person"

        # Refined object list: Focus on mobile phones and suspicious handheld items
        self._suspicious_objects = {
            "cell phone": ("MOBILE_PHONE_DETECTED", "CRITICAL", "Mobile device identified"),
            "book": ("UNAUTHORIZED_MATERIAL_DETECTED", "LOW", "Reference material in view"),
            "remote": ("UNAUTHORIZED_DEVICE_DETECTED", "MEDIUM", "Remote control detected"),
        }

    def _load_model(self) -> None:
        if self._model is not None:
            return
        try:
            # YOLO26x is large; we load it once and move to GPU
            self._model = YOLO(self.model_name)
            logger.info(f"YOLO26x loaded on {self.device}")
        except Exception as exc:
            logger.error(f"Failed to load YOLO model: {exc}")
            raise

    def detect(self, frame: np.ndarray) -> List[DetectionResult]:
        self._load_model()
        results: List[DetectionResult] = []

        try:
            # Native YOLO26 inference (NMS is handled internally)
            detections = self._model.predict(
                frame,
                conf=self.confidence,
                verbose=False,
                device=self.device,
                imgsz=self.imgsz,
                half=True if self.device == "cuda:0" else False # Use FP16 for speed on RTX 3060
            )

            person_count = 0
            
            for det in detections:
                for box in det.boxes:
                    cls_id = int(box.cls[0])
                    conf = float(box.conf[0])
                    class_name = self._model.names[cls_id]

                    # 1. Person Logic
                    if class_name == "person":
                        person_count += 1
                    
                    # 2. Suspicious Object Logic
                    elif class_name in self._suspicious_objects:
                        v_type, sev, msg = self._suspicious_objects[class_name]
                        results.append(DetectionResult(
                            violation_type=v_type,
                            confidence=conf,
                            severity=sev,
                            details=f"{msg} (conf: {conf:.1%})",
                            detected=True,
                        ))

            # --- Post-Processing Rules ---

            # RULE: Multiple Persons (Immediate Critical)
            if person_count > 1:
                results.append(DetectionResult(
                    violation_type="MULTIPLE_PERSON_DETECTED",
                    confidence=0.95,
                    severity="CRITICAL",
                    details=f"Security alert: {person_count} people detected in room",
                    detected=True,
                ))

            # RULE: No Person (Temporal Smoothing)
            if person_count == 0:
                self.person_miss_buffer += 1
                if self.person_miss_buffer >= self.MISS_THRESHOLD:
                    results.append(DetectionResult(
                        violation_type="NO_PERSON_DETECTED",
                        confidence=1.0,
                        severity="HIGH",
                        details="Candidate has left the camera field of view",
                        detected=True,
                    ))
            else:
                self.person_miss_buffer = 0 # Reset if they appear again

        except Exception as exc:
            logger.error(f"YOLO Inference Error: {exc}")

        return results