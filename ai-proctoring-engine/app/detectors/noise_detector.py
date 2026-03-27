<<<<<<< Updated upstream
"""
Audio monitoring detector.

Computes RMS level, voice-band energy ratio, and a coarse harmonic
complexity score to flag suspicious background conversation attempts.
"""
import logging
from typing import List

import numpy as np

from app.detectors.models import DetectionResult

logger = logging.getLogger(__name__)


class NoiseDetector:
    """Detect suspicious audio patterns from raw PCM chunks."""

    def __init__(self, threshold: float = 0.7) -> None:
        self.threshold = threshold

    @staticmethod
    def _voice_band_ratio(magnitudes: np.ndarray, freqs: np.ndarray) -> float:
        total_energy = float(np.sum(magnitudes))
        if total_energy <= 0:
            return 0.0
        voice_mask = (freqs >= 300.0) & (freqs <= 3400.0)
        voice_energy = float(np.sum(magnitudes[voice_mask]))
        return voice_energy / total_energy

    @staticmethod
    def _peak_complexity(magnitudes: np.ndarray) -> int:
        # Local-maximum count as a lightweight proxy for overlapping voices.
        if magnitudes.size < 3:
            return 0
        peaks = (magnitudes[1:-1] > magnitudes[:-2]) & (magnitudes[1:-1] > magnitudes[2:])
        return int(np.count_nonzero(peaks))

    def analyze(self, audio_data: bytes, sample_rate: int = 16000) -> List[DetectionResult]:
        """Analyse *audio_data* (raw 16-bit PCM) and return detected violations."""
        detections: List[DetectionResult] = []

        try:
            audio_array = np.frombuffer(audio_data, dtype=np.int16).astype(np.float32)
            if len(audio_array) == 0:
                return detections

            # Normalise to [-1.0, 1.0] range
            audio_array /= 32768.0
            rms = float(np.sqrt(np.mean(audio_array ** 2)))

            if rms > self.threshold:
                detections.append(DetectionResult(
                    violation_type="NOISE_DETECTED",
                    confidence=round(min(rms, 1.0), 3),
                    severity="MEDIUM",
                    details=f"Suspicious audio level detected (RMS: {rms:.3f})",
                    detected=True,
                ))

            fft = np.fft.rfft(audio_array)
            magnitudes = np.abs(fft)
            freqs = np.fft.rfftfreq(audio_array.size, d=1.0 / sample_rate)

            voice_ratio = self._voice_band_ratio(magnitudes, freqs)
            peak_count = self._peak_complexity(magnitudes)

            if rms > 0.03 and voice_ratio > 0.35:
                detections.append(DetectionResult(
                    violation_type="VOICE_ACTIVITY_DETECTED",
                    confidence=round(min(1.0, voice_ratio), 3),
                    severity="MEDIUM",
                    details=(
                        "Possible background speech detected "
                        f"(voice-band ratio: {voice_ratio:.2f})"
                    ),
                    detected=True,
                ))

            if rms > 0.04 and voice_ratio > 0.45 and peak_count > 180:
                detections.append(DetectionResult(
                    violation_type="MULTIPLE_SPEAKERS_DETECTED",
                    confidence=0.82,
                    severity="HIGH",
                    details=(
                        "Audio complexity indicates possible multiple speakers "
                        f"(peaks: {peak_count}, voice-band ratio: {voice_ratio:.2f})"
                    ),
                    detected=True,
                ))

        except Exception as exc:
            logger.error("Noise detection error: %s", exc)

        return detections
=======
"""
Audio monitoring detector.

Computes RMS level, voice-band energy ratio, and a coarse harmonic
complexity score to flag suspicious background conversation attempts.
"""
import logging
from typing import List

import numpy as np

from app.detectors.models import DetectionResult

logger = logging.getLogger(__name__)


class NoiseDetector:
    """Detect suspicious audio patterns from raw PCM chunks."""

    def __init__(self, threshold: float = 0.7) -> None:
        self.threshold = threshold

    @staticmethod
    def _voice_band_ratio(magnitudes: np.ndarray, freqs: np.ndarray) -> float:
        total_energy = float(np.sum(magnitudes))
        if total_energy <= 0:
            return 0.0
        voice_mask = (freqs >= 300.0) & (freqs <= 3400.0)
        voice_energy = float(np.sum(magnitudes[voice_mask]))
        return voice_energy / total_energy

    @staticmethod
    def _peak_complexity(magnitudes: np.ndarray) -> int:
        # Local-maximum count as a lightweight proxy for overlapping voices.
        if magnitudes.size < 3:
            return 0
        peaks = (magnitudes[1:-1] > magnitudes[:-2]) & (magnitudes[1:-1] > magnitudes[2:])
        return int(np.count_nonzero(peaks))

    def analyze(self, audio_data: bytes, sample_rate: int = 16000) -> List[DetectionResult]:
        """Analyse *audio_data* (raw 16-bit PCM) and return detected violations."""
        detections: List[DetectionResult] = []

        try:
            audio_array = np.frombuffer(audio_data, dtype=np.int16).astype(np.float32)
            if len(audio_array) == 0:
                return detections

            # Normalise to [-1.0, 1.0] range
            audio_array /= 32768.0
            rms = float(np.sqrt(np.mean(audio_array ** 2)))

            if rms > self.threshold:
                detections.append(DetectionResult(
                    violation_type="NOISE_DETECTED",
                    confidence=round(min(rms, 1.0), 3),
                    severity="MEDIUM",
                    details=f"Suspicious audio level detected (RMS: {rms:.3f})",
                    detected=True,
                ))

            fft = np.fft.rfft(audio_array)
            magnitudes = np.abs(fft)
            freqs = np.fft.rfftfreq(audio_array.size, d=1.0 / sample_rate)

            voice_ratio = self._voice_band_ratio(magnitudes, freqs)
            peak_count = self._peak_complexity(magnitudes)

            if rms > 0.03 and voice_ratio > 0.35:
                detections.append(DetectionResult(
                    violation_type="VOICE_ACTIVITY_DETECTED",
                    confidence=round(min(1.0, voice_ratio), 3),
                    severity="MEDIUM",
                    details=(
                        "Possible background speech detected "
                        f"(voice-band ratio: {voice_ratio:.2f})"
                    ),
                    detected=True,
                ))

            if rms > 0.04 and voice_ratio > 0.45 and peak_count > 180:
                detections.append(DetectionResult(
                    violation_type="MULTIPLE_SPEAKERS_DETECTED",
                    confidence=0.82,
                    severity="HIGH",
                    details=(
                        "Audio complexity indicates possible multiple speakers "
                        f"(peaks: {peak_count}, voice-band ratio: {voice_ratio:.2f})"
                    ),
                    detected=True,
                ))

        except Exception as exc:
            logger.error("Noise detection error: %s", exc)

        return detections
>>>>>>> Stashed changes
