"""
Detectors sub-package.

Public re-exports so callers can write:
    from app.detectors import ProctoringAnalyzer, DetectionResult
"""
from app.detectors.models import DetectionResult, SessionState
from app.detectors.analyzer import ProctoringAnalyzer

__all__ = [
    "DetectionResult",
    "SessionState",
    "ProctoringAnalyzer",
]
