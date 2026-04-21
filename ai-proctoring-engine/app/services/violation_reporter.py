"""
Violation reporter – sends detected violations to the Spring Boot backend.
"""
import logging

import requests

import config
from app.services.session_store import session_store

logger = logging.getLogger(__name__)

_http = requests.Session()
_adapter = requests.adapters.HTTPAdapter(pool_connections=32, pool_maxsize=64)
_http.mount("http://", _adapter)
_http.mount("https://", _adapter)


def report_violation(session_id: str, violation: dict) -> None:
    """POST *violation* to the backend violation endpoint."""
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
        response = _http.post(
            config.BACKEND_VIOLATION_ENDPOINT,
            json=payload,
            headers={"X-AI-Callback-Secret": config.AI_CALLBACK_SECRET},
            timeout=3,
        )
        if response.status_code != 200:
            logger.warning("Backend violation report returned HTTP %d", response.status_code)
    except requests.RequestException as exc:
        logger.error("Failed to deliver violation to backend: %s", exc)

    session_store.record_violation(session_id, violation)
