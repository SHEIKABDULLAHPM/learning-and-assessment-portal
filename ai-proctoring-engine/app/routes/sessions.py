"""
Session-lifecycle blueprint.

Endpoints
---------
POST /api/ai/start_proctoring   – create a new proctoring session
POST /api/ai/stop_proctoring    – terminate a session
GET  /api/ai/session_status/<id> – session metadata snapshot
GET  /api/ai/violations/<id>    – all violations recorded for a session
"""
import logging

from flask import Blueprint, current_app, request, jsonify

from app.services.session_store import session_store

logger = logging.getLogger(__name__)

sessions_bp = Blueprint("sessions", __name__, url_prefix="/api/ai")


def _error(code: str, message: str, status: int):
    return jsonify({"error": code, "message": message}), status


@sessions_bp.post("/start_proctoring")
def start_proctoring():
    """Start a proctoring session for a student."""
    data = request.get_json(silent=True) or {}
    session_id = str(data.get("sessionId", "")).strip()
    student_id = data.get("studentId")
    assessment_id = data.get("assessmentId")

    if not session_id or not student_id or not assessment_id:
        return _error("INVALID_REQUEST", "sessionId, studentId, and assessmentId are required", 400)

    try:
        session_store.create(session_id, student_id, assessment_id)
    except ValueError as exc:
        message = str(exc)
        if "already active" in message.lower():
            return _error("SESSION_ALREADY_ACTIVE", "Session is already active", 409)
        return _error("SESSION_CAPACITY_REACHED", message, 503)

    current_app.analyzer.get_or_create_session(session_id)
    logger.info("Proctoring started – session=%s student=%s", session_id, student_id)

    return jsonify({
        "status": "started",
        "sessionId": session_id,
        "message": "Proctoring session started successfully",
    })


@sessions_bp.post("/stop_proctoring")
def stop_proctoring():
    """Terminate a proctoring session."""
    data = request.get_json(silent=True) or {}
    session_id = str(data.get("sessionId", "")).strip()

    if not session_store.remove(session_id):
        return _error("SESSION_NOT_ACTIVE", "Session is not active", 404)

    current_app.analyzer.remove_session(session_id)
    logger.info("Proctoring stopped – session=%s", session_id)
    return jsonify({"status": "stopped", "sessionId": session_id})


@sessions_bp.get("/session_status/<session_id>")
def session_status(session_id: str):
    """Return a lightweight metadata snapshot for *session_id*."""
    meta = session_store.get(session_id)
    if meta is None:
        return _error("SESSION_NOT_ACTIVE", "Session is not active", 404)

    return jsonify({
        "sessionId": session_id,
        "studentId": meta["studentId"],
        "assessmentId": meta["assessmentId"],
        "startedAt": meta["startedAt"],
        "frameCount": meta["frameCount"],
        "violationCount": len(meta["violations"]),
        "identityVerified": bool(meta.get("identityVerified", False)),
        "identityConfidence": round(float(meta.get("identityConfidence", 0.0) or 0.0), 3),
        "hasProfileReference": bool(meta.get("profileEmbedding")),
        "hasRegistrationReference": bool(meta.get("registrationEmbedding")),
    })


@sessions_bp.get("/violations/<session_id>")
def get_violations(session_id: str):
    """Return all violations recorded for *session_id*."""
    meta = session_store.get(session_id)
    if meta is None:
        return _error("SESSION_NOT_ACTIVE", "Session is not active", 404)

    return jsonify({
        "sessionId": session_id,
        "violations": meta["violations"],
    })
