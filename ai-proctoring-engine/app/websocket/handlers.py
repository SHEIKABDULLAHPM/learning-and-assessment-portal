"""
SocketIO WebSocket event handlers.

This module is intentionally imported for its *side effects*: the
``@socketio.on(...)`` decorators register handlers on the shared
``socketio`` instance imported from ``app.extensions``.

Events
------
connect            – client connected
disconnect         – client disconnected
join_session       – join a proctoring session room
leave_session      – leave a proctoring session room
video_frame        – real-time frame analysis (preferred over REST)
audio_data         – real-time audio noise analysis
"""
import base64
import logging
from datetime import datetime, timezone

from flask import current_app, request
from flask_socketio import emit, join_room, leave_room

from app.extensions import socketio
from app.services.session_store import session_store
from app.services.violation_reporter import report_violation
from app.utils.frame import decode_frame
import config

logger = logging.getLogger(__name__)


# ── Connection events ─────────────────────────────────────────────────────────

@socketio.on("connect")
def on_connect():
    auth_header = request.headers.get("X-AI-Service-Key", "")
    if auth_header != config.AI_SERVICE_API_KEY:
        logger.warning("WebSocket connect rejected: invalid API key (sid=%s)", request.sid)
        return False
    logger.info("WebSocket client connected: sid=%s", request.sid)


@socketio.on("disconnect")
def on_disconnect():
    logger.info("WebSocket client disconnected: sid=%s", request.sid)


# ── Room management ───────────────────────────────────────────────────────────

@socketio.on("join_session")
def on_join_session(data: dict):
    """Subscribe the client to the proctoring-session broadcast room."""
    session_id = str(data.get("sessionId", "")).strip()
    if session_id:
        join_room(session_id)
        emit("session_joined", {"sessionId": session_id, "status": "joined"})
        logger.info("Client %s joined session room: %s", request.sid, session_id)


@socketio.on("leave_session")
def on_leave_session(data: dict):
    session_id = str(data.get("sessionId", "")).strip()
    if session_id:
        leave_room(session_id)
        emit("session_left", {"sessionId": session_id})


# ── Real-time analysis ────────────────────────────────────────────────────────

@socketio.on("video_frame")
def on_video_frame(data: dict):
    """Analyse a webcam frame and broadcast violations to the session room.

    Frames are skipped at a configurable rate (``FRAME_SKIP``) to keep
    CPU usage manageable without degrading detection quality.
    """
    session_id = str(data.get("sessionId", "")).strip()
    image_data = data.get("imageData", "")

    if not session_id or not session_store.exists(session_id):
        return

    if len(image_data) > config.MAX_FRAME_BASE64_CHARS:
        logger.warning(
            "Oversized frame rejected (sid=%s, size=%d)",
            request.sid, len(image_data),
        )
        emit("frame_error", {"error": "FRAME_TOO_LARGE", "message": "Frame exceeds maximum allowed size"})
        return

    try:
        frame_count = session_store.increment_frame(session_id)
    except KeyError:
        return

    # Throttle processing – only analyse every Nth frame
    if frame_count % config.FRAME_SKIP != 0:
        return

    try:
        session_store.update_latest_frame(session_id, image_data)
        frame = decode_frame(image_data)
        violations = current_app.analyzer.analyze_frame(session_id, frame)

        if not violations:
            return

        meta = session_store.get(session_id)
        timestamp = datetime.now(timezone.utc).isoformat()

        for violation in violations:
            violation.update({
                "sessionId": session_id,
                "studentId": meta["studentId"],
                "assessmentId": meta["assessmentId"],
                "timestamp": timestamp,
            })
            report_violation(session_id, violation)

        socketio.emit(
            "violation_detected",
            {
                "sessionId": session_id,
                "studentId": meta["studentId"],
                "assessmentId": meta["assessmentId"],
                "violations": violations,
            },
            room=session_id,
        )

    except Exception as exc:
        logger.exception("WebSocket frame processing error (sid=%s): %s", request.sid, exc)
        emit("frame_error", {"error": "PROCESSING_FAILED", "message": "Frame analysis failed"})


@socketio.on("audio_data")
def on_audio_data(data: dict):
    """Analyse an audio chunk and broadcast any noise violations."""
    session_id = str(data.get("sessionId", "")).strip()
    audio_b64 = data.get("audioData", "")
    try:
        sample_rate = int(data.get("sampleRate") or 0)
    except (TypeError, ValueError):
        sample_rate = 0
    if sample_rate <= 0:
        sample_rate = 16000

    if not session_id or not session_store.exists(session_id):
        return

    try:
        audio_bytes = base64.b64decode(audio_b64)
        violations = current_app.analyzer.analyze_audio(session_id, audio_bytes, sample_rate)

        if not violations:
            return

        meta = session_store.get(session_id)
        timestamp = datetime.now(timezone.utc).isoformat()

        for violation in violations:
            violation.update({
                "sessionId": session_id,
                "studentId": meta["studentId"],
                "assessmentId": meta["assessmentId"],
                "timestamp": timestamp,
            })
            report_violation(session_id, violation)

        socketio.emit(
            "violation_detected",
            {
                "sessionId": session_id,
                "studentId": meta["studentId"],
                "assessmentId": meta["assessmentId"],
                "violations": violations,
            },
            room=session_id,
        )

    except Exception as exc:
        logger.error("WebSocket audio processing error: %s", exc)
