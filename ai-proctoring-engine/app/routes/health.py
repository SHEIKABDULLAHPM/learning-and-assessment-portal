"""
Health-check blueprint.

GET /health – lightweight liveness probe for Docker / load-balancer.
"""
import logging

from flask import Blueprint, jsonify, current_app

from app.services.session_store import session_store

logger = logging.getLogger(__name__)

health_bp = Blueprint("health", __name__)


@health_bp.get("/health")
def health_check():
    """Return service status and the number of currently active sessions."""
    return jsonify({
        "status": "healthy",
        "activeSessions": session_store.count(),
        "models": current_app.analyzer.model_status(),
    })
