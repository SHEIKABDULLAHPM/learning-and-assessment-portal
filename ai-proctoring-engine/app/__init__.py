"""
AI Proctoring Engine – application factory.

Usage
-----
    from app import create_app
    from app.extensions import socketio

    flask_app = create_app()          # returns a configured Flask instance
    socketio.run(flask_app, ...)      # starts the eventlet server
"""
import logging
import os
import threading

from flask import Flask, jsonify, request
from flask_cors import CORS
import numpy as np

import config
from app.extensions import socketio

logger = logging.getLogger(__name__)

# Set once the one-time model warm-up finishes; /api/ai/* requests return 503
# until then so early calls cannot race the model load / first-time download.
_READY = threading.Event()


def _configure_runtime_env() -> None:
    os.environ.setdefault("DEEPFACE_HOME", config.DEEPFACE_HOME)
    os.environ.setdefault("OMP_NUM_THREADS", config.OMP_NUM_THREADS)
    os.environ.setdefault("MKL_NUM_THREADS", config.MKL_NUM_THREADS)
    os.environ.setdefault("TF_NUM_INTRAOP_THREADS", config.TF_NUM_INTRAOP_THREADS)
    os.environ.setdefault("TF_NUM_INTEROP_THREADS", config.TF_NUM_INTEROP_THREADS)
    os.environ.setdefault("TF_FORCE_GPU_ALLOW_GROWTH", "true")
    os.environ.setdefault("CUDA_MODULE_LOADING", "LAZY")
    os.environ.setdefault("PYTORCH_CUDA_ALLOC_CONF", "max_split_size_mb:128")
    os.environ.setdefault("FACE_DETECTOR_FALLBACK_BACKEND", config.FACE_DETECTOR_FALLBACK_BACKEND)
    os.environ.setdefault("FACE_DETECTION_RETRY_ENHANCE", "true" if config.FACE_DETECTION_RETRY_ENHANCE else "false")


def _log_gpu_diagnostics() -> None:
    if os.getenv("GPU_DIAGNOSTICS", "false").lower() != "true":
        return
    try:
        import torch
        if torch.cuda.is_available():
            logger.info("Torch CUDA available: %s", torch.version.cuda)
            logger.info("Torch device count: %s", torch.cuda.device_count())
            if torch.cuda.device_count() > 0:
                logger.info("Torch device 0: %s", torch.cuda.get_device_name(0))
        else:
            logger.warning("Torch CUDA not available.")
    except Exception as exc:
        logger.warning("Torch diagnostics failed: %s", exc)

    try:
        import tensorflow as tf
        gpus = tf.config.list_physical_devices("GPU")
        if gpus:
            logger.info("TensorFlow GPUs detected: %s", len(gpus))
        else:
            logger.warning("TensorFlow did not detect GPUs.")
    except Exception as exc:
        logger.warning("TensorFlow diagnostics failed: %s", exc)


def _warmup_models(app: Flask) -> None:
    if not config.WARMUP_MODELS:
        _READY.set()
        return

    def _run() -> None:
        try:
            with app.app_context():
                logger.info("Starting model warm-up...")
                app.analyzer.warmup()
                warmup = app.analyzer._create_synthetic_face()
                app.analyzer.analyze_frame("__warmup__", warmup)
                app.analyzer.remove_session("__warmup__")
                logger.info("Model warm-up complete.")
        except Exception as exc:
            logger.warning("Model warm-up failed: %s", exc)
        finally:
            # Always unblock requests (best-effort serve) — a failed warm-up must
            # not deadlock the engine behind a 503 forever.
            _READY.set()

    threading.Thread(target=_run, daemon=True).start()


def create_app() -> Flask:
    """Create, configure, and return the Flask application."""
    _configure_runtime_env()
    app = Flask(__name__)
    app.config["SECRET_KEY"] = config.SECRET_KEY

    # ── CORS ─────────────────────────────────────────────────────
    CORS(app, resources={r"/*": {"origins": config.CORS_ALLOWED_ORIGINS}})

    # ── SocketIO ──────────────────────────────────────────────────
    socketio.init_app(app, cors_allowed_origins=config.SOCKET_ALLOWED_ORIGINS, async_mode="eventlet")

    @app.before_request
    def enforce_ai_service_key():
        if not request.path.startswith("/api/ai/"):
            return None

        # Do not race the one-time model warm-up (DeepFace weights can download on
        # first use, ~100MB). Reject early requests cleanly instead of returning
        # misleading no-face/failed results.
        if not _READY.is_set():
            return jsonify({"error": "ENGINE_STARTING", "message": "AI engine is warming up; please retry shortly"}), 503

        supplied_key = request.headers.get("X-AI-Service-Key")
        if supplied_key != config.AI_SERVICE_API_KEY:
            return jsonify({"error": "UNAUTHORIZED", "message": "Invalid AI service key"}), 401
        return None

    # ── Shared analyzer singleton (accessible via current_app.analyzer) ──
    from app.detectors.analyzer import ProctoringAnalyzer
    app.analyzer = ProctoringAnalyzer({
        "yolo_confidence": config.YOLO_CONFIDENCE,
        "yolo_model": config.YOLO_MODEL,
        "yolo_device": config.YOLO_DEVICE,
        "yolo_imgsz": config.YOLO_IMGSZ,
        "max_processing_width": config.MAX_PROCESSING_WIDTH,
        "face_verify_interval": config.FACE_VERIFY_INTERVAL,
        "head_pose_interval": config.HEAD_POSE_INTERVAL,
        "face_match_threshold": config.FACE_MATCH_THRESHOLD,
        "continuous_profile_match": config.CONTINUOUS_PROFILE_MATCH_ENABLED,
        "identity_mismatch_consecutive_frames": config.IDENTITY_MISMATCH_CONSECUTIVE_FRAMES,
        "identity_mismatch_severity": config.IDENTITY_MISMATCH_SEVERITY,
        "multiple_face_consecutive_frames": config.MULTIPLE_FACE_CONSECUTIVE_FRAMES,
        "multiple_face_cooldown_seconds": config.MULTIPLE_FACE_COOLDOWN_SECONDS,
        "head_pose_threshold": config.HEAD_POSE_THRESHOLD,
        "eye_closed_threshold": config.EYE_CLOSED_THRESHOLD,
        "noise_threshold": config.NOISE_THRESHOLD,
    })

    # ── Register blueprints ───────────────────────────────────────
    from app.routes.health import health_bp
    from app.routes.sessions import sessions_bp
    from app.routes.analysis import analysis_bp

    app.register_blueprint(health_bp)
    app.register_blueprint(sessions_bp)
    app.register_blueprint(analysis_bp)

    # ── Register WebSocket handlers (side-effect import) ─────────
    # Avoid shadowing the local ``app`` variable with the package name.
    from app.websocket import handlers as _handlers  # noqa: F401

    logger.info("Application factory complete – blueprints and WebSocket handlers registered.")
    _log_gpu_diagnostics()
    _warmup_models(app)
    return app
