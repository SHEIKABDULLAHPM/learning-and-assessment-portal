"""
Violation reporter – sends detected violations to the Spring Boot backend.

Kept as a standalone module so that routing, WebSocket handlers, and the
REST endpoints can all call ``report_violation`` without duplicating the
HTTP logic.
"""
import logging

import requests

import config
from app.services.session_store import session_store

logger = logging.getLogger(__name__)


def report_violation(session_id: str, violation: dict) -> None:
    """POST *violation* to the backend violation endpoint.

    The call is best-effort: network errors are logged but never raise.
    The violation is also appended to the in-memory session log.

    Parameters
    ----------
    session_id:
        Active session identifier.
    violation:
        Dict with keys ``violationType``, ``confidence``, and ``details``.
    """
    meta = session_store.get(session_id) or {}

    payload = {
        "sessionId": session_id,
        "studentId": meta.get("studentId"),
        "assessmentId": meta.get("assessmentId"),
        "violationType": violation["violationType"],
        "confidence": violation["confidence"],
        "details": violation["details"],
    }

    try:
        response = requests.post(
            config.BACKEND_VIOLATION_ENDPOINT,
            json=payload,
            timeout=5,
        )
        if response.status_code != 200:
            logger.warning(
                "Backend violation report returned HTTP %d", response.status_code
            )
    except requests.RequestException as exc:
        logger.error("Failed to deliver violation to backend: %s", exc)

    # Always persist locally so the REST status endpoint stays consistent
    session_store.record_violation(session_id, violation)
