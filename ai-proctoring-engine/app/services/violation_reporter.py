"""
Violation reporter - sends detected violation events to the Spring Boot backend.

The backend's /api/proctoring/violations/ingest endpoint ONLY accepts *signed*
requests: an HMAC-SHA256 over "<ts>.<nonce>.<body>" with the shared
AI_CALLBACK_SECRET. No plaintext/shared-secret header is accepted, so a leaked
or guessed secret value alone cannot forge violations.
"""
import base64
import hashlib
import hmac
import json
import logging
import time
import uuid

import requests

import config
from app.services.session_store import session_store

logger = logging.getLogger(__name__)

_http = requests.Session()
_adapter = requests.adapters.HTTPAdapter(pool_connections=32, pool_maxsize=64)
_http.mount("http://", _adapter)
_http.mount("https://", _adapter)


def _build_auth_headers(body: bytes):
    timestamp = str(int(time.time()))
    nonce = uuid.uuid4().hex
    payload = f"{timestamp}.{nonce}.{body.decode('utf-8')}"
    signature = base64.b64encode(
        hmac.new(config.AI_CALLBACK_SECRET.encode("utf-8"), payload.encode("utf-8"), hashlib.sha256).digest()
    ).decode("utf-8")
    return {
        "X-AI-Api-Key": config.AI_SERVICE_API_KEY,
        "X-AI-Signature": signature,
        "X-AI-Nonce": nonce,
        "X-AI-Timestamp": timestamp,
        "Content-Type": "application/json",
    }


def report_violation(session_id: str, violation: dict) -> None:
    """POST *violation* to the backend violation endpoint via HMAC-signed request."""
    meta = session_store.get(session_id) or {}

    payload = {
        "sessionId": session_id,
        "studentId": meta.get("studentId"),
        "assessmentId": meta.get("assessmentId"),
        "violationType": violation["violationType"],
        "severity": violation.get("severity", "MEDIUM"),
        "confidence": violation["confidence"],
        "details": violation["details"],
    }

    try:
        body = json.dumps(
            payload, ensure_ascii=False, separators=(",", ":")
        ).encode("utf-8")
        response = _http.post(
            config.BACKEND_VIOLATION_ENDPOINT,
            data=body,
            headers=_build_auth_headers(body),
            timeout=3,
        )
        if response.status_code != 200:
            logger.warning(
                "Backend violation report returned HTTP %d: body=%s",
                response.status_code,
                response.text[:400],
            )
    except requests.RequestException as exc:
        logger.error("Failed to deliver violation to backend: %s", exc)

    session_store.record_violation(session_id, violation)
