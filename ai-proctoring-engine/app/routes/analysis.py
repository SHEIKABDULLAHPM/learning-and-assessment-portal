import base64
import logging
import threading
from flask import Blueprint, current_app, request, jsonify
from app.services.session_store import session_store
from app.services.violation_reporter import report_violation
from app.utils.frame import decode_frame

logger = logging.getLogger(__name__)

analysis_bp = Blueprint("analysis", __name__, url_prefix="/api/ai")

# Threshold for baseline face registration quality
FACE_REGISTRATION_CONFIDENCE_THRESHOLD = 0.75

def background_report(session_id, violations):
    """Helper to report violations without blocking the main AI thread."""
    for violation in violations:
        try:
            report_violation(session_id, violation)
        except Exception as e:
            logger.error(f"Async violation report failed for session {session_id}: {e}")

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
        
        # Using the optimized get_embedding logic
        embedding, face_confidence = current_app.analyzer.face_verifier.get_embedding_with_confidence(frame)

        if embedding is None:
            return jsonify({
                "error": "No face detected",
                "details": "Please ensure you are in a well-lit area and looking directly at the camera."
            }), 422 # Unprocessable Entity

        current_app.analyzer.set_reference_embedding(session_id, embedding)
        
        normalized_confidence = max(0.0, min(1.0, float(face_confidence or 0.0)))
        identity_verified = normalized_confidence >= FACE_REGISTRATION_CONFIDENCE_THRESHOLD

        logger.info(f"Face Registered | Session: {session_id} | Conf: {normalized_confidence:.2%}")

        return jsonify({
            "status": "registered",
            "sessionId": session_id,
            "faceConfidence": round(normalized_confidence, 3),
            "identityVerified": identity_verified,
            "canProceed": identity_verified
        }), 200

    except Exception as exc:
        logger.error(f"Face registration critical failure: {exc}")
        return jsonify({"error": "Internal image processing error"}), 500
    finally:
        if 'frame' in locals(): del frame # Clean up large memory object

@analysis_bp.post("/analyze_frame")
def analyze_frame():
    """Analyse a single webcam frame submitted via REST."""
    data = request.get_json(silent=True) or {}
    session_id = str(data.get("sessionId", "")).strip()
    image_data = data.get("imageData", "")

    if not session_id or not image_data:
        return jsonify({"error": "Missing data"}), 400

    if not session_store.exists(session_id):
        return jsonify({"error": "Session inactive"}), 404

    try:
        frame = decode_frame(image_data)
        violations = current_app.analyzer.analyze_frame(session_id, frame)
        frame_count = session_store.increment_frame(session_id)

        # Optimization: Report violations in a background thread to return 200 faster
        if violations:
            threading.Thread(target=background_report, args=(session_id, violations)).start()

        return jsonify({
            "success": True,
            "violations": violations,
            "frameCount": frame_count
        })

    except Exception as exc:
        logger.error(f"Inference error: {exc}")
        return jsonify({"error": "AI Inference failed"}), 500
    finally:
        if 'frame' in locals(): del frame

@analysis_bp.post("/analyze_audio")
def analyze_audio():
    """Analyse raw PCM audio for noise violations."""
    data = request.get_json(silent=True) or {}
    session_id = data.get("sessionId")
    audio_b64 = data.get("audioData")

    if not session_id or not audio_b64:
        return jsonify({"error": "Missing audio payload"}), 400

    try:
        audio_bytes = base64.b64decode(audio_b64)
        violations = current_app.analyzer.analyze_audio(session_id, audio_bytes)

        if violations:
            threading.Thread(target=background_report, args=(session_id, violations)).start()

        return jsonify({"violations": violations})

    except Exception as exc:
        logger.error(f"Audio processing error: {exc}")
        return jsonify({"error": "Audio analysis failed"}), 500