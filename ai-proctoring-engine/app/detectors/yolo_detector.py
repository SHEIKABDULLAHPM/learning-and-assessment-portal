import json
import logging
from typing import Dict, List, Tuple

import numpy as np
import torch
from ultralytics import YOLO

import config
from app.detectors.models import DetectionResult

logger = logging.getLogger(__name__)

_DEFAULT_SUSPICIOUS_OBJECTS = {
    "cell phone": ("MOBILE_PHONE_DETECTED", "CRITICAL", "Mobile device identified"),
    "book": ("UNAUTHORIZED_MATERIAL_DETECTED", "LOW", "Reference material in view"),
    "remote": ("UNAUTHORIZED_DEVICE_DETECTED", "MEDIUM", "Remote control detected"),
    "laptop": ("UNAUTHORIZED_DEVICE_DETECTED", "MEDIUM", "Second laptop / device detected"),
}


def _intersection_area(
    box_a: Tuple[float, float, float, float], box_b: Tuple[float, float, float, float]
) -> float:
    """Area of the intersection of two xyxy boxes."""
    ax1, ay1, ax2, ay2 = box_a
    bx1, by1, bx2, by2 = box_b
    ix1, iy1 = max(ax1, bx1), max(ay1, by1)
    ix2, iy2 = min(ax2, bx2), min(ay2, by2)
    return max(0.0, ix2 - ix1) * max(0.0, iy2 - iy1)


def _box_area(box: Tuple[float, float, float, float]) -> float:
    return max(0.0, box[2] - box[0]) * max(0.0, box[3] - box[1])


def _iou(box_a: Tuple[float, float, float, float], box_b: Tuple[float, float, float, float]) -> float:
    """Intersection-over-union of two xyxy boxes."""
    inter = _intersection_area(box_a, box_b)
    if inter <= 0:
        return 0.0
    union = _box_area(box_a) + _box_area(box_b) - inter
    return inter / union if union > 0 else 0.0


def _same_person_boxes(
    box_a: Tuple[float, float, float, float],
    box_b: Tuple[float, float, float, float],
    iou_threshold: float,
    containment_threshold: float,
) -> bool:
    """True when two person boxes describe the SAME person.

    Two boxes describe one person when they either nearly coincide (duplicate
    detections of the same box) or one is effectively nested inside the other
    (e.g. a head/torso box inside a full-body box). Merely overlapping boxes —
    the normal case for two people standing near each other — are kept as
    distinct people so multiple-face detection still fires.
    """
    if _iou(box_a, box_b) >= iou_threshold:
        return True
    smaller = min(_box_area(box_a), _box_area(box_b))
    if smaller <= 0:
        return False
    return _intersection_area(box_a, box_b) / smaller >= containment_threshold


def _merge_overlapping_person_boxes(
    boxes: List[Tuple[float, float, float, float]],
    iou_threshold: float,
    containment_threshold: float,
) -> List[Tuple[float, float, float, float]]:
    """Collapse duplicate person boxes that describe the SAME person, keeping the
    largest box per person. YOLO frequently emits multiple boxes for one person
    (a full-body box plus a duplicate/nested head-torso box); without this they
    would be counted as separate people and trigger false MULTIPLE_FACE_DETECTED
    alerts. Two genuinely different adjacent people are NOT merged (their boxes
    overlap but are neither near-identical nor nested), so a real second occupant
    is still detected and reported."""
    if iou_threshold <= 0 and containment_threshold <= 0:
        return boxes
    if len(boxes) < 2:
        return boxes
    ordered = sorted(boxes, key=_box_area, reverse=True)
    merged: List[Tuple[float, float, float, float]] = []
    for box in ordered:
        if any(
            _same_person_boxes(box, kept, iou_threshold, containment_threshold) for kept in merged
        ):
            continue
        merged.append(box)
    return merged


def _load_suspicious_objects() -> Dict[str, Tuple[str, str, str]]:
    """Load the suspicious-object class map, optionally overridden by SUSPICIOUS_OBJECTS_JSON."""
    raw = (config.SUSPICIOUS_OBJECTS_JSON or "").strip()
    if not raw:
        return dict(_DEFAULT_SUSPICIOUS_OBJECTS)
    try:
        parsed = json.loads(raw)
        result: Dict[str, Tuple[str, str, str]] = {}
        for cls_name, spec in parsed.items():
            if not isinstance(spec, dict):
                continue
            result[cls_name] = (
                str(spec.get("type", "SUSPICIOUS_OBJECT_DETECTED")),
                str(spec.get("severity", "MEDIUM")),
                str(spec.get("message", f"{cls_name} detected")),
            )
        if not result:
            result = dict(_DEFAULT_SUSPICIOUS_OBJECTS)
        logger.info("Loaded %d suspicious object classes from SUSPICIOUS_OBJECTS", len(result))
        return result
    except Exception as exc:
        logger.warning("Invalid SUSPICIOUS_OBJECTS JSON (%s); using defaults", exc)
        return dict(_DEFAULT_SUSPICIOUS_OBJECTS)


class YOLODetector:
    def __init__(
        self,
        confidence: float = 0.30,
        model_name: str = "yolov8n.pt",
        imgsz: int = 640,
        device: str = "auto",
    ) -> None:
        self.confidence = confidence
        self.model_name = model_name
        self.imgsz = imgsz
        self.device = self._resolve_device(device)
        self._use_fp16 = bool(config.YOLO_USE_FP16 and self.device != "cpu")
        self.multiple_face_enabled = bool(config.MULTIPLE_FACE_ENABLED)
        self.min_person_area = float(config.MIN_PERSON_AREA)
        self.min_secondary_area = float(config.MULTIPLE_FACE_MIN_SECONDARY_AREA)

        if self.device != "cpu":
            torch.backends.cudnn.benchmark = True

        self._model = None

        self._suspicious_objects = _load_suspicious_objects()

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
        min_person_area = frame_area * self.min_person_area
        person_boxes = []
        person_count = 0  # set a default so a mid-inference failure doesn't NameError on return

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

            person_boxes = _merge_overlapping_person_boxes(
                person_boxes, config.PERSON_BOX_IOU_THRESHOLD, config.PERSON_BOX_CONTAINMENT_THRESHOLD
            )

            person_count = len(person_boxes)
            if (
                person_count > 1
                and self.multiple_face_enabled
            ):
                largest = sorted(person_boxes, key=lambda b: (b[2]-b[0])*(b[3]-b[1]), reverse=True)
                secondary_area = (largest[1][2] - largest[1][0]) * (largest[1][3] - largest[1][1])
                if secondary_area >= frame_area * self.min_secondary_area:
                    results.append(
                        DetectionResult(
                            violation_type="MULTIPLE_FACE_DETECTED",
                            confidence=0.95,
                            severity="CRITICAL",
                            details=f"Security alert: {person_count} people detected in room",
                            detected=True,
                        )
                    )

        except Exception as exc:
            logger.error("YOLO inference error: %s", exc)
            return results, person_count

        return results, person_count
