import logging
from typing import List
import numpy as np
from app.detectors.models import DetectionResult

logger = logging.getLogger(__name__)

class NoiseDetector:
    """Detect suspicious audio patterns using adaptive noise floor and spectral analysis."""

    def __init__(self, threshold: float = 0.5) -> None:
        # Normalised [-1,1] RMS above this triggers EXCESSIVE_NOISE. 0.5 is a very
        # loud sound (shout); the separate VOICE_ACTIVITY check (voice-band ratio
        # + spectral entropy) catches speech without needing this high RMS gate.
        self.threshold = threshold
        # Simple tracking of background noise to avoid false positives in loud rooms
        self.background_rms = 0.01 
        self.ADAPTATION_RATE = 0.05

    @staticmethod
    def _voice_band_ratio(magnitudes: np.ndarray, freqs: np.ndarray) -> float:
        total_energy = float(np.sum(magnitudes))
        if total_energy <= 0:
            return 0.0
        # Narrowed to 500Hz-3000Hz where human speech is most distinct from AC/Fan hum
        voice_mask = (freqs >= 500.0) & (freqs <= 3000.0)
        voice_energy = float(np.sum(magnitudes[voice_mask]))
        return voice_energy / total_energy

    @staticmethod
    def _spectral_entropy(magnitudes: np.ndarray) -> float:
        """Computes spectral entropy as a proxy for 'speech vs noise'."""
        psd = magnitudes**2
        total = np.sum(psd)
        if total <= 0:
            return 0.0
        psd_norm = psd / total
        # Avoid log(0)
        psd_norm = psd_norm[psd_norm > 0]
        return -np.sum(psd_norm * np.log2(psd_norm))

    def analyze(self, audio_data: bytes, sample_rate: int = 16000) -> List[DetectionResult]:
        detections: List[DetectionResult] = []

        try:
            audio_array = np.frombuffer(audio_data, dtype=np.int16).astype(np.float32)
            if len(audio_array) == 0:
                return detections

            # Normalise to [-1.0, 1.0]
            audio_array /= 32768.0
            
            # 1. Compute RMS
            rms = float(np.sqrt(np.mean(audio_array ** 2)))
            
            # Adaptive background tracking: if sound is consistent, it's likely a fan.
            self.background_rms = (1 - self.ADAPTATION_RATE) * self.background_rms + self.ADAPTATION_RATE * rms

            # 2. Check for sudden loud noise (Thresholding)
            if rms > self.threshold:
                detections.append(DetectionResult(
                    violation_type="EXCESSIVE_NOISE",
                    confidence=round(min(rms / self.threshold, 1.0), 3),
                    severity="LOW",
                    details=f"Sudden loud noise detected (RMS: {rms:.3f})",
                    detected=True,
                ))

            # 3. Spectral Analysis for Speech
            fft = np.fft.rfft(audio_array)
            magnitudes = np.abs(fft)
            freqs = np.fft.rfftfreq(audio_array.size, d=1.0 / sample_rate)  

            voice_ratio = self._voice_band_ratio(magnitudes, freqs)
            entropy = self._spectral_entropy(magnitudes)

            # SPEECH LOGIC: Speech usually has lower entropy than white noise 
            # and higher energy in the voice band.
            # We compare the current RMS against the background floor.
            if rms > (self.background_rms * 2.0) and rms > 0.04:
                if voice_ratio > 0.45 and entropy < 12.5:
                    detections.append(DetectionResult(
                        violation_type="VOICE_ACTIVITY_DETECTED",
                        confidence=round(min(1.0, voice_ratio), 3),
                        severity="MEDIUM",
                        details="Human speech patterns detected in background",
                        detected=True,
                    ))

                # 4. Multi-Speaker Logic
                # Overlapping voices significantly increase spectral complexity (Entropy)
                if voice_ratio > 0.55 and entropy > 14.5:
                    detections.append(DetectionResult(
                        violation_type="MULTIPLE_SPEAKERS_DETECTED",
                        confidence=0.85,
                        severity="HIGH",
                        details="Complex spectral patterns suggest multiple active speakers",
                        detected=True,
                    ))

        except Exception as exc:
            logger.error("Noise detection error: %s", exc)

        return detections
