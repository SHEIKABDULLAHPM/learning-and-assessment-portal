import base64
import logging
import os
import threading
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone

from flask import Blueprint, current_app, jsonify, request

import config
from app.services.session_store import session_store
from app.services.violation_reporter import report_violation
from app.utils.frame import decode_frame

logger = logging.getLogger(__name__)

analysis_bp = Blueprint("analysis", __name__, url_prefix="/api/ai")

FACE_REGISTRATION_CONFIDENCE_THRESHOLD = float(
    os.environ.get("FACE_REGISTRATION_CONFIDENCE_THRESHOLD", "0.55")
)

_ANALYSIS_EXECUTOR = ThreadPoolExecutor(max_workers=max(1, config.REST_ANALYSIS_WORKERS))
_AUDIO_EXECUTOR = ThreadPoolExecutor(max_workers=2)
_ACTIVE_FRAME_SESSIONS: set[str] = set()
_ACTIVE_LOCK = threading.Lock()


def _error(code: str, message: str, status: int):
    return jsonify({"error": code, "message": message}), status


def _validate_active_session(session_id: str):
    if not session_store.exists(session_id):
        return _error("SESSION_NOT_ACTIVE", "Session is not active", 404)
    return None


def _add_violation_metadata(session_id: str, violation: dict) -> dict:
    meta = session_store.get(session_id) or {}
    enriched = dict(violation)
    enriched.update(
        {
            "sessionId": session_id,
            "studentId": meta.get("studentId"),
            "assessmentId": meta.get("assessmentId"),
            "timestamp": datetime.now(timezone.utc).isoformat(),
        }
    )
    return enriched


def _report_violations(session_id: str, violations: list[dict]) -> None:
    for violation in violations:
        try:
            report_violation(session_id, violation)
        except Exception as exc:
            logger.error("Async violation report failed for session %s: %s", session_id, exc)


def _run_frame_analysis(session_id: str, b64_image: str, app) -> None:
    try:
        with app.app_context():
            frame = decode_frame(b64_image)
            violations = current_app.analyzer.analyze_frame(session_id, frame)
            if not violations:
                return
            enriched = [_add_violation_metadata(session_id, v) for v in violations]
            _report_violations(session_id, enriched)
    except Exception:
        logger.exception("Background AI error for session %s", session_id)
    finally:
        with _ACTIVE_LOCK:
            _ACTIVE_FRAME_SESSIONS.discard(session_id)


@analysis_bp.post("/register_face")
def register_face():
    data = request.get_json(silent=True) or {}
    session_id = str(data.get("sessionId", "")).strip()
    image_data = data.get("imageData", "")

    if not session_id or not image_data:
        return _error("INVALID_REQUEST", "sessionId and imageData are required", 400)

    inactive = _validate_active_session(session_id)
    if inactive is not None:
        return inactive

    if len(image_data) > config.MAX_FRAME_BASE64_CHARS:
        return _error("PAYLOAD_TOO_LARGE", "Frame payload exceeds configured size limit", 413)

    try:
        frame = decode_frame(image_data)
        embedding, face_confidence = current_app.analyzer.face_verifier.get_embedding_with_confidence(frame)

        if embedding is None:
            return (
                jsonify(
                    {
                        "error": "FACE_NOT_DETECTED",
                        "message": "No face detected",
                        "details": "Please ensure you are in a well-lit area and looking directly at the camera.",
                    }
                ),
                422,
            )

        current_app.analyzer.set_reference_embedding(session_id, embedding)
        normalized_confidence = max(0.0, min(1.0, float(face_confidence or 0.0)))
        identity_verified = normalized_confidence >= FACE_REGISTRATION_CONFIDENCE_THRESHOLD

        logger.info("Face registered | session=%s | conf=%.2f", session_id, normalized_confidence)

        return (
            jsonify(
                {
                    "status": "registered",
                    "sessionId": session_id,
                    "faceConfidence": round(normalized_confidence, 3),
                    "confidenceThreshold": FACE_REGISTRATION_CONFIDENCE_THRESHOLD,
                    "identityVerified": identity_verified,
                    "canProceed": identity_verified,
                }
            ),
            200,
        )

    except Exception:
        logger.exception("Face registration critical failure")
        return _error("INTERNAL_ERROR", "Internal image processing error", 500)


@analysis_bp.post("/analyze_frame")
def analyze_frame():
    data = request.get_json(silent=True) or {}
    session_id = str(data.get("sessionId", "")).strip()
    image_data = data.get("imageData", "")

    if not session_id or not image_data:
        return _error("INVALID_REQUEST", "sessionId and imageData are required", 400)

    inactive = _validate_active_session(session_id)
    if inactive is not None:
        return inactive

    if len(image_data) > config.MAX_FRAME_BASE64_CHARS:
        return _error("PAYLOAD_TOO_LARGE", "Frame payload exceeds configured size limit", 413)

    session_store.update_latest_frame(session_id, image_data)

    try:
        frame_count = session_store.increment_frame(session_id)
    except KeyError:
        return _error("SESSION_NOT_ACTIVE", "Session is not active", 404)

    if frame_count % config.FRAME_SKIP != 0:
        return (
            jsonify(
                {
                    "success": True,
                    "message": "Frame skipped by throttle",
                    "frameCount": frame_count,
                    "processing_ms": 0,
                    "violations": [],
                }
            ),
            200,
        )

    with _ACTIVE_LOCK:
        if session_id in _ACTIVE_FRAME_SESSIONS:
            return (
                jsonify(
                    {
                        "success": True,
                        "message": "Frame dropped due to in-flight analysis",
                        "frameCount": frame_count,
                        "processing_ms": 0,
                        "violations": [],
                    }
                ),
                202,
            )
        _ACTIVE_FRAME_SESSIONS.add(session_id)

    try:
        _ANALYSIS_EXECUTOR.submit(
            _run_frame_analysis, session_id, image_data, current_app._get_current_object()
        )
    except Exception:
        with _ACTIVE_LOCK:
            _ACTIVE_FRAME_SESSIONS.discard(session_id)
        logger.exception("Failed to enqueue frame analysis for session %s", session_id)
        return _error("ANALYSIS_UNAVAILABLE", "Frame analysis queue unavailable", 503)

    return (
        jsonify(
            {
                "success": True,
                "message": "Frame accepted for async AI processing",
                "frameCount": frame_count,
                "processing_ms": 0,
                "violations": [],
            }
        ),
        202,
    )


@analysis_bp.post("/analyze_audio")
def analyze_audio():
    data = request.get_json(silent=True) or {}
    session_id = str(data.get("sessionId", "")).strip()
    audio_b64 = data.get("audioData")

    if not session_id or not audio_b64:
        return _error("INVALID_REQUEST", "sessionId and audioData are required", 400)

    inactive = _validate_active_session(session_id)
    if inactive is not None:
        return inactive

    if len(audio_b64) > config.MAX_AUDIO_BASE64_CHARS:
        return _error("PAYLOAD_TOO_LARGE", "Audio payload exceeds configured size limit", 413)

    try:
        audio_bytes = base64.b64decode(audio_b64)
        if len(audio_bytes) > config.MAX_AUDIO_BYTES:
            return _error("PAYLOAD_TOO_LARGE", "Decoded audio exceeds configured size limit", 413)

        violations = current_app.analyzer.analyze_audio(session_id, audio_bytes)

        if violations:
            enriched = [_add_violation_metadata(session_id, v) for v in violations]
            _AUDIO_EXECUTOR.submit(_report_violations, session_id, enriched)

        return jsonify({"violations": violations})

    except Exception:
        logger.exception("Audio processing error")
        return _error("INTERNAL_ERROR", "Audio analysis failed", 500)
