import base64
import logging
import os
import threading
from datetime import datetime, timezone

from flask import Blueprint, current_app, jsonify, request

import config
from app.extensions import socketio
from app.services.session_store import session_store
from app.services.violation_reporter import report_violation
from app.utils.frame import decode_frame

logger = logging.getLogger(__name__)

analysis_bp = Blueprint("analysis", __name__, url_prefix="/api/ai")

# Cosine-similarity / face-confidence threshold used during face registration for
# identity verification. The live webcam capture must match the profile photo at
# or above this similarity. Set to 0.45: well above FaceNet's operational floor
# (~0.32, DeepFace's Facenet cosine-distance threshold of 0.68) so clear
# impostors are rejected, while genuine same-person matches still pass under
# normal lighting / different face distances.
FACE_REGISTRATION_CONFIDENCE_THRESHOLD = float(
    os.environ.get("FACE_REGISTRATION_CONFIDENCE_THRESHOLD", "0.45")
)

_ACTIVE_FRAME_SESSIONS: set[str] = set()
_ACTIVE_LOCK = threading.Lock()
_ACCEPT_SEMAPHORE = threading.BoundedSemaphore(
    max(1, config.REST_ANALYSIS_WORKERS) + max(0, config.MAX_ANALYSIS_QUEUE)
)


def _submit_analysis(session_id: str, image_data: str, app) -> bool:
    """Submit a frame-analysis task using eventlet's background scheduler.

    Uses ``socketio.start_background_task`` (which delegates to
    ``eventlet.spawn``) instead of ``ThreadPoolExecutor``.  Under a gunicorn
    ``-k eventlet`` worker, ``ThreadPoolExecutor`` greenlets are not reliably
    scheduled by the eventlet hub when the main thread returns immediately
    after submitting a task — the hub never yields to them.  Eventlet's native
    spawn, by contrast, registers the greenlet with the hub so it runs
    immediately without blocking the request.
    """
    if _ACCEPT_SEMAPHORE.acquire(blocking=False):
        socketio.start_background_task(_run_frame_analysis, session_id, image_data, app)
        return True
    return False


def _error(code: str, message: str, status: int):
    return jsonify({"error": code, "message": message}), status


def _validate_active_session(session_id: str):
    if not session_store.exists(session_id):
        return _error("SESSION_NOT_ACTIVE", "Session is not active", 404)
    return None


def _identity_status_payload(session_id: str) -> dict:
    """Best-effort continuous identity status for *session_id*.

    The frame analysis runs asynchronously, so this reflects the most recently
    analyzed frame. ``identityMatch`` mirrors ``identityVerified`` so the backend
    can use a single field to drive continuous identity-mismatch handling.
    """
    meta = session_store.get(session_id) or {}
    verified = bool(meta.get("identityVerified", False))
    confidence = float(meta.get("identityConfidence", 0.0) or 0.0)
    return {
        "identityVerified": verified,
        "identityMatch": verified,
        "identityConfidence": round(confidence, 3),
    }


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
            # Persist the latest continuous identity status so session_status and
            # future analyze_frame responses can surface it to the backend.
            identity = current_app.analyzer.identity_status(session_id)
            session_store.set_identity_status(
                session_id, identity["identityVerified"], identity["identityConfidence"]
            )
            if not violations:
                return
            logger.warning(
                "Violations for session %s: %s",
                session_id,
                [{"type": v.get("violationType"), "conf": round(float(v.get("confidence", 0)), 2), "details": v.get("details")} for v in violations],
            )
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
    # Profile photo used to verify that the captured face belongs to the
    # student's profile picture. With PROFILE_PHOTO_REQUIRED enabled (default)
    # this is MANDATORY — there is no confidence-only fallback, because identity
    # can only be proven by matching the live capture against the profile photo.
    reference_image_data = data.get("referenceImageData", "")

    if not session_id or not image_data:
        return _error("INVALID_REQUEST", "sessionId and imageData are required", 400)

    inactive = _validate_active_session(session_id)
    if inactive is not None:
        return inactive

    if len(image_data) > config.MAX_FRAME_BASE64_CHARS:
        return _error("PAYLOAD_TOO_LARGE", "Frame payload exceeds configured size limit", 413)

    # Validate the profile-photo requirement BEFORE any expensive DeepFace
    # inference, so a student without a profile photo gets an immediate,
    # actionable error instead of wasting compute on the live frame first.
    if config.PROFILE_PHOTO_REQUIRED and not reference_image_data:
        return (
            jsonify(
                {
                    "error": "PROFILE_PHOTO_REQUIRED",
                    "message": "A profile photo is required for identity verification",
                    "details": "Please upload a clear photo of your face in your profile before starting the assessment.",
                }
            ),
            422,
        )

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

        try:
            reference_frame = decode_frame(reference_image_data)
            reference_embedding, _ = current_app.analyzer.face_verifier.get_embedding_with_confidence(reference_frame)
        except ValueError:
            return _error(
                "INVALID_PROFILE_PHOTO",
                "The profile photo is not a valid image",
                400,
            )
        except Exception:
            reference_embedding = None

        if reference_embedding is None:
            return (
                jsonify(
                    {
                        "error": "PROFILE_FACE_NOT_DETECTED",
                        "message": "No face detected in profile photo",
                        "details": "A valid profile photo is required for identity verification. Please upload a clear photo of your face in your profile.",
                    }
                ),
                422,
            )

        import numpy as np

        ref = np.asarray(reference_embedding, dtype=np.float32)
        cur = np.asarray(embedding, dtype=np.float32)
        if ref.shape == cur.shape and np.linalg.norm(ref) > 0 and np.linalg.norm(cur) > 0:
            ref = ref / np.linalg.norm(ref)
            cur = cur / np.linalg.norm(cur)
            similarity = float(np.dot(ref, cur))
        else:
            similarity = 0.0

        # The profile photo is the authoritative identity. The live capture is
        # the person who is actually present. Continuous verification during the
        # exam then re-checks every Nth frame against BOTH references, so the
        # same person must stay in front of the camera for the whole session.
        normalized_confidence = max(0.0, min(1.0, float(face_confidence or 0.0)))
        identity_verified = similarity >= FACE_REGISTRATION_CONFIDENCE_THRESHOLD

        # Only persist the reference embeddings when the identity match passed.
        # Persisting an impostor/mismatched capture would let a wrong person be
        # used as the continuous-verification reference for this session.
        if identity_verified:
            current_app.analyzer.set_reference_embedding(session_id, embedding)
            current_app.analyzer.set_profile_embedding(session_id, reference_embedding)
            current_app.analyzer.set_identity(session_id, True, similarity)
            session_store.set_registration_embedding(session_id, embedding.tolist())
            session_store.set_profile_embedding(session_id, reference_embedding.tolist())

        session_store.set_identity_status(session_id, identity_verified, similarity)

        logger.info(
            "Face registered vs profile | session=%s | match_sim=%.2f | threshold=%.2f | verified=%s",
            session_id,
            similarity,
            FACE_REGISTRATION_CONFIDENCE_THRESHOLD,
            identity_verified,
        )

        return (
            jsonify(
                {
                    "status": "registered",
                    "sessionId": session_id,
                    "faceConfidence": round(normalized_confidence, 3),
                    "confidenceThreshold": FACE_REGISTRATION_CONFIDENCE_THRESHOLD,
                    "identityVerified": identity_verified,
                    "canProceed": identity_verified,
                    "profileSimilarity": round(similarity, 3),
                    "profileMatch": identity_verified,
                }
            ),
            200,
        )

    except ValueError:
        logger.warning("Face registration rejected: undecodable live frame payload for session %s", session_id)
        return _error("INVALID_FRAME", "The captured frame is not a valid image", 400)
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
                        **_identity_status_payload(session_id),
                    }
                ),
                202,
            )
        _ACTIVE_FRAME_SESSIONS.add(session_id)

    try:
        submitted = _submit_analysis(session_id, image_data, current_app._get_current_object())
        if not submitted:
            # Queue is saturated; drop the frame without blocking the session loop.
            with _ACTIVE_LOCK:
                _ACTIVE_FRAME_SESSIONS.discard(session_id)
            return (
                jsonify(
                    {
                        "success": False,
                        "message": "Frame dropped: analysis queue full",
                        "frameCount": frame_count,
                        "violations": [],
                        **_identity_status_payload(session_id),
                    }
                ),
                202,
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
                **_identity_status_payload(session_id),
            }
        ),
        202,
    )


@analysis_bp.post("/analyze_audio")
def analyze_audio():
    data = request.get_json(silent=True) or {}
    session_id = str(data.get("sessionId", "")).strip()
    audio_b64 = data.get("audioData")
    # True sample rate (Hz) of the captured PCM chunk. Browsers capture at the
    # hardware rate (typically 44.1/48 kHz), not the engine's 16 kHz default, so
    # the spectral speech logic must be told the real rate to keep its voice-band
    # and entropy thresholds meaningful.
    try:
        sample_rate = int(data.get("sampleRate") or 0)
    except (TypeError, ValueError):
        sample_rate = 0
    if sample_rate <= 0:
        sample_rate = 16000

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

        violations = current_app.analyzer.analyze_audio(session_id, audio_bytes, sample_rate)

        if violations:
            enriched = [_add_violation_metadata(session_id, v) for v in violations]
            socketio.start_background_task(_report_violations, session_id, enriched)

        return jsonify({"violations": violations})

    except Exception:
        logger.exception("Audio processing error")
        return _error("INTERNAL_ERROR", "Audio analysis failed", 500)
