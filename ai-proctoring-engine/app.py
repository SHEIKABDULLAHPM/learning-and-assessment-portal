"""
app.py – LEGACY ENTRY POINT (kept for reference only)
======================================================
This file has been superseded by the modular ``app/`` package.

    New entry point  →  main.py          (gunicorn: ``main:app``)
    App factory      →  app/__init__.py  (``create_app()``)
    Detectors        →  app/detectors/
    Services         →  app/services/
    Routes           →  app/routes/
    WebSocket        →  app/websocket/

Do NOT import from this module in new code.
"""
# ---------------------------------------------------------------------------
# Backward-compatibility shim: re-export the Flask ``app`` instance so that
# any tool still referencing ``app:app`` continues to work during migration.
# ---------------------------------------------------------------------------
from main import flask_app as app  # noqa: F401 – required by gunicorn ``app:app`` shim
