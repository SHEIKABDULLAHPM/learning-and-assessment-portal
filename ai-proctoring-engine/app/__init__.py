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

from flask import Flask
from flask_cors import CORS

import config
from app.extensions import socketio

logger = logging.getLogger(__name__)


def create_app() -> Flask:
    """Create, configure, and return the Flask application."""
    app = Flask(__name__)
    app.config["SECRET_KEY"] = config.SECRET_KEY

    # ── CORS ─────────────────────────────────────────────────────
    CORS(app, resources={r"/*": {"origins": "*"}})

    # ── SocketIO ──────────────────────────────────────────────────
    socketio.init_app(app, cors_allowed_origins="*", async_mode="gevent")

    # ── Shared analyzer singleton (accessible via current_app.analyzer) ──
    from app.detectors.analyzer import ProctoringAnalyzer
    app.analyzer = ProctoringAnalyzer({
        "yolo_confidence": config.YOLO_CONFIDENCE,
        "yolo_model": config.YOLO_MODEL,
        "yolo_device": config.YOLO_DEVICE,
        "yolo_imgsz": config.YOLO_IMGSZ,
        "face_match_threshold": config.FACE_MATCH_THRESHOLD,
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
    return app
