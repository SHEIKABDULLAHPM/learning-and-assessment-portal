"""
AI Proctoring Engine – entry point.

Gunicorn reference: ``main:flask_app``
Direct run:        ``python main.py``
"""
import logging

from app import create_app
from app.extensions import socketio
import config

# ── Logging ───────────────────────────────────────────────────────────────────
logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(name)s: %(message)s",
)

# ── Application ───────────────────────────────────────────────────────────────
# Use a distinct name to avoid shadowing the ``app`` package module.
flask_app = create_app()

# ── Dev server ────────────────────────────────────────────────────────────────
if __name__ == "__main__":
    socketio.run(flask_app, host="0.0.0.0", port=5000, debug=config.DEBUG)
