"""
Audio noise detector.

Computes the RMS level of a raw PCM audio buffer and raises a
``NOISE_DETECTED`` violation when the level exceeds the configured
threshold.
"""
import logging

import numpy as np

from app.detectors.models import DetectionResult

logger = logging.getLogger(__name__)


class NoiseDetector:
    """Raises a violation when background audio exceeds *threshold* RMS."""

    def __init__(self, threshold: float = 0.7) -> None:
        self.threshold = threshold

    def analyze(self, audio_data: bytes, sample_rate: int = 16000) -> DetectionResult:
        """Analyse *audio_data* (raw 16-bit PCM) and return a DetectionResult."""
        try:
            audio_array = np.frombuffer(audio_data, dtype=np.int16).astype(np.float32)
            if len(audio_array) == 0:
                return DetectionResult(detected=False)

            # Normalise to [-1.0, 1.0] range
            audio_array /= 32768.0
            rms = float(np.sqrt(np.mean(audio_array ** 2)))

            if rms > self.threshold:
                return DetectionResult(
                    violation_type="NOISE_DETECTED",
                    confidence=round(min(rms, 1.0), 3),
                    details=f"Suspicious audio level detected (RMS: {rms:.3f})",
                    detected=True,
                )

        except Exception as exc:
            logger.error("Noise detection error: %s", exc)

        return DetectionResult(detected=False)
