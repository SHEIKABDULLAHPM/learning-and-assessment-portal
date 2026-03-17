"""
Frame and audio analysis blueprint.

Endpoints
---------
POST /api/ai/register_face   – register the student's reference face embedding
POST /api/ai/analyze_frame   – analyse a single webcam frame (REST fallback)
POST /api/ai/analyze_audio   – analyse a raw audio chunk for noise detection
"""
import base64
import logging

import cv2
import numpy as np
from flask import Blueprint, current_app, request, jsonify

from app.services.session_store import session_store
from app.services.violation_reporter import report_violation
from app.utils.frame import decode_frame

logger = logging.getLogger(__name__)

analysis_bp = Blueprint("analysis", __name__, url_prefix="/api/ai")


@analysis_bp.post("/register_face")
def register_face():
    """Decode *imageData* and store a Facenet embedding for identity checks."""
    data = request.get_json(silent=True) or {}
    session_id = str(data.get("sessionId", "")).strip()
    image_data = data.get("imageData", "")

    if not session_id or not image_data:
        return jsonify({"error": "sessionId and imageData are required"}), 400

    try:
        frame = decode_frame(image_data)
        embedding = current_app.analyzer.face_verifier.get_embedding(frame)

        if embedding is None:
            return jsonify({"error": "No face detected in the provided image"}), 400

        current_app.analyzer.set_reference_embedding(session_id, embedding)
        logger.info("Face registered – session=%s", session_id)

        return jsonify({
            "status": "registered",
            "sessionId": session_id,
            "message": "Face embedding registered successfully",
        })

    except Exception as exc:
        logger.error("Face registration error: %s", exc)
        return jsonify({"error": "Failed to process face image"}), 500


@analysis_bp.post("/analyze_frame")
def analyze_frame():
    """Analyse a single webcam frame submitted via REST (WebSocket preferred)."""
    data = request.get_json(silent=True) or {}
    session_id = str(data.get("sessionId", "")).strip()
    image_data = data.get("imageData", "")

    if not session_id or not image_data:
        return jsonify({"error": "sessionId and imageData are required"}), 400

    if not session_store.exists(session_id):
        return jsonify({"error": "Session is not active"}), 404

    try:
        frame = decode_frame(image_data)
        violations = current_app.analyzer.analyze_frame(session_id, frame)
        frame_count = session_store.increment_frame(session_id)

        for violation in violations:
            report_violation(session_id, violation)

        return jsonify({"violations": violations, "frameCount": frame_count})

    except Exception as exc:
        logger.error("Frame analysis error: %s", exc)
        return jsonify({"error": "Frame analysis failed"}), 500


@analysis_bp.post("/analyze_audio")
def analyze_audio():
    """Analyse a base64-encoded raw PCM audio chunk for noise violations."""
    data = request.get_json(silent=True) or {}
    session_id = str(data.get("sessionId", "")).strip()
    audio_b64 = data.get("audioData", "")

    if not session_id or not audio_b64:
        return jsonify({"error": "sessionId and audioData are required"}), 400

    if not session_store.exists(session_id):
        return jsonify({"error": "Session is not active"}), 404

    try:
        audio_bytes = base64.b64decode(audio_b64)
        violations = current_app.analyzer.analyze_audio(session_id, audio_bytes)

        for violation in violations:
            report_violation(session_id, violation)

        return jsonify({"violations": violations})

    except Exception as exc:
        logger.error("Audio analysis error: %s", exc)
        return jsonify({"error": "Audio analysis failed"}), 500
