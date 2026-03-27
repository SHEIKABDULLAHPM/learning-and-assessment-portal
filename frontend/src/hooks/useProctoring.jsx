import { useEffect, useRef, useCallback, useState, useMemo } from 'react';
import {
  startProctoringSession,
  registerFace,
  analyzeFrame,
  analyzeAudio,
  updateMediaStatus,
  startApprovedSession,
  endProctoringSession,
  getSessionStatus,
  getMyActiveSession,
  heartbeat,
} from '../features/proctoring/proctoringService';
import useWebSocket from './useWebSocket';

const CAPTURE_INTERVAL_MS = 1500; // send a frame every 1.5 seconds
const HEARTBEAT_INTERVAL_MS = 10000;
const SCREEN_MONITOR_INTERVAL_MS = 2000;
const SCREEN_BLACK_THRESHOLD = 8;
const SCREEN_BLACK_CONSECUTIVE_LIMIT = 3;
const SCREEN_FREEZE_CONSECUTIVE_LIMIT = 6;
const VIOLATION_COOLDOWN_MS = 10000;
const SCREEN_FRAME_SYNC_INTERVAL_MS = 2500;
const FACE_CAPTURE_MAX_ATTEMPTS = 6;
const FACE_CAPTURE_RETRY_DELAY_MS = 300;
const ANALYSIS_FAILURE_WARNING_THRESHOLD = 3;
const AUDIO_ANALYSIS_INTERVAL_MS = 3000;

const extractApiErrorMessage = (err, fallback) => {
  const data = err?.response?.data;

  if (typeof data === 'string' && data.trim()) return data;

  // Spring ProblemDetail shape may place useful text in title/detail.
  const problemTitle = typeof data?.title === 'string' ? data.title : null;
  const problemDetail = typeof data?.detail === 'string' ? data.detail : null;
  const problemStatus = Number.isFinite(Number(data?.status)) ? Number(data.status) : null;

  const details = [
    data?.message,
    data?.error,
    problemDetail,
    problemTitle,
    data?.detail,
    data?.reason,
    err?.message,
  ].filter((value) => typeof value === 'string' && value.trim());

  if (details[0]) return details[0];

  if (problemStatus) {
    return `Request failed (${problemStatus}). ${fallback}`;
  }

  return fallback;
};

/**
 * useProctoring - manages webcam capture, face registration, and
 * periodic frame analysis for a proctored exam session.
 */
export default function useProctoring({
  assessmentId,
  studentId,
  enabled = false,
  existingSessionId,
  onViolation,
  onWarning,
  onStatusChange,
} = {}) {
  const [session, setSession] = useState(null);
  const [status, setStatus] = useState('IDLE');
  const [sessionToken, setSessionToken] = useState(null);
  const [webcamReady, setWebcamReady] = useState(false);
  const [screenReady, setScreenReady] = useState(false);
  const [identityVerification, setIdentityVerification] = useState({
    verified: false,
    confidence: null,
    threshold: null,
  });
  const [mediaErrors, setMediaErrors] = useState({ webcam: null, screen: null });
  const videoRef = useRef(null);
  const canvasRef = useRef(null);
  const streamRef = useRef(null);
  const screenStreamRef = useRef(null);
  const intervalRef = useRef(null);
  const heartbeatRef = useRef(null);
  const frameCounterRef = useRef(0);
  const startExamInFlightRef = useRef(false);
  const screenMonitorRef = useRef(null);
  const screenVideoElRef = useRef(null);
  const screenCanvasElRef = useRef(null);
  const lastScreenFingerprintRef = useRef(null);
  const staleScreenCountRef = useRef(0);
  const blackScreenCountRef = useRef(0);
  const lastViolationAtRef = useRef({});
  const lastScreenMediaSyncAtRef = useRef(0);
  const analysisInFlightRef = useRef(false);
  const screenSyncInFlightRef = useRef(false);
  const consecutiveAnalysisFailuresRef = useRef(0);
  const audioIntervalRef = useRef(null);
  const audioContextRef = useRef(null);
  const audioAnalyserRef = useRef(null);
  const audioInFlightRef = useRef(false);

  const emitViolation = useCallback(
    (violationType, message, details = {}) => {
      const now = Date.now();
      const lastAt = lastViolationAtRef.current[violationType] || 0;
      if (now - lastAt < VIOLATION_COOLDOWN_MS) return;
      lastViolationAtRef.current[violationType] = now;

      onViolation?.({
        event: 'VIOLATION',
        violationType,
        message,
        timestamp: new Date(now).toISOString(),
        ...details,
      });
    },
    [onViolation]
  );

  const encodeFloat32ToBase64Pcm16 = useCallback((samples) => {
    const int16 = new Int16Array(samples.length);
    for (let i = 0; i < samples.length; i += 1) {
      const s = Math.max(-1, Math.min(1, samples[i]));
      int16[i] = s < 0 ? s * 32768 : s * 32767;
    }

    const byteView = new Uint8Array(int16.buffer);
    let binary = '';
    const chunkSize = 0x8000;
    for (let i = 0; i < byteView.length; i += chunkSize) {
      const chunk = byteView.subarray(i, i + chunkSize);
      binary += String.fromCharCode(...chunk);
    }
    return btoa(binary);
  }, []);

  const stopAudioMonitor = useCallback(() => {
    if (audioIntervalRef.current) {
      clearInterval(audioIntervalRef.current);
      audioIntervalRef.current = null;
    }
    if (audioContextRef.current) {
      audioContextRef.current.close().catch(() => {});
      audioContextRef.current = null;
    }
    audioAnalyserRef.current = null;
  }, []);

  const startAudioMonitor = useCallback(
    (sid, token) => {
      if (!streamRef.current || !token || !sid) return;

      stopAudioMonitor();

      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      if (!AudioCtx) return;

      try {
        const audioContext = new AudioCtx();
        const source = audioContext.createMediaStreamSource(streamRef.current);
        const analyser = audioContext.createAnalyser();
        analyser.fftSize = 2048;
        analyser.smoothingTimeConstant = 0.4;

        source.connect(analyser);

        audioContextRef.current = audioContext;
        audioAnalyserRef.current = analyser;

        const floatBuffer = new Float32Array(analyser.fftSize);
        let chunkCounter = 0;

        audioIntervalRef.current = setInterval(async () => {
          if (!audioAnalyserRef.current || audioInFlightRef.current) return;

          audioAnalyserRef.current.getFloatTimeDomainData(floatBuffer);
          const audioBase64 = encodeFloat32ToBase64Pcm16(floatBuffer);
          if (!audioBase64) return;

          audioInFlightRef.current = true;
          try {
            const clientTimestamp = Date.now();
            chunkCounter += 1;
            const result = await analyzeAudio(
              sid,
              token,
              audioBase64,
              `audio-${chunkCounter}`,
              clientTimestamp
            );

            const violations = Array.isArray(result?.violations) ? result.violations : [];
            violations.forEach((violation) => {
              const violationType =
                violation?.violationType ||
                violation?.violation ||
                'UNKNOWN_AUDIO_VIOLATION';

              emitViolation(
                violationType,
                violation?.details || `${violationType} detected by AI audio monitoring`,
                {
                  severity: violation?.severity,
                  confidence: violation?.confidence,
                  frameId: violation?.frameId,
                  detectedAt: violation?.timestamp,
                }
              );
            });
          } catch {
            // audio analysis failures are expected during reconnect windows
          } finally {
            audioInFlightRef.current = false;
          }
        }, AUDIO_ANALYSIS_INTERVAL_MS);
      } catch {
        // best-effort fallback: audio monitoring disabled if WebAudio init fails
      }
    },
    [encodeFloat32ToBase64Pcm16, emitViolation, stopAudioMonitor]
  );

  // WebSocket for real-time updates
  const sessionId = session?.sessionId;

  const handleWsMessage = useCallback(
    (data) => {
      if (data.event === 'WARNING') {
        onWarning?.(data);
      } else if (data.event === 'VIOLATION') {
        onViolation?.(data);
      } else if (data.status) {
        setStatus(data.status);
        onStatusChange?.(data);
      }
    },
    [onViolation, onWarning, onStatusChange]
  );

  useWebSocket({
    enabled: !!sessionId,
    subscriptions: sessionId
      ? [{ destination: `/topic/proctoring/session/${sessionId}/status`, callback: handleWsMessage }]
      : [],
  });

  const initWebcam = useCallback(async () => {
    try {
      if (!navigator.mediaDevices?.getUserMedia) {
        setMediaErrors({
          webcam: {
            message: 'Camera APIs are not available in this browser.',
            code: 'NOT_SUPPORTED',
          },
        });
        setWebcamReady(false);
        return false;
      }

      const stream = await navigator.mediaDevices.getUserMedia({
        video: {
          width: { ideal: 960, max: 1280 },
          height: { ideal: 540, max: 720 },
          frameRate: { ideal: 15, max: 24 },
          facingMode: 'user',
        },
        audio: true,
      });
      streamRef.current = stream;
      if (videoRef.current) {
        videoRef.current.srcObject = stream;
      }
      setWebcamReady(true);
      setMediaErrors((prev) => ({ ...prev, webcam: null }));
      return true;
    } catch (err) {
      console.error('Webcam access denied:', err);
      setWebcamReady(false);
      setMediaErrors((prev) => ({
        ...prev,
        webcam: {
          message: err?.message || 'Unable to access camera. Please allow permissions and retry.',
          code: err?.name || 'WEBCAM_ERROR',
        },
      }));
      return false;
    }
  }, []);

  const initScreenShare = useCallback(async () => {
    try {
      if (screenMonitorRef.current) {
        clearInterval(screenMonitorRef.current);
        screenMonitorRef.current = null;
      }
      if (screenVideoElRef.current) {
        screenVideoElRef.current.srcObject = null;
        screenVideoElRef.current = null;
      }
      if (screenStreamRef.current) {
        screenStreamRef.current.getTracks().forEach((t) => {
          t.onended = null;
          t.onmute = null;
          t.stop();
        });
        screenStreamRef.current = null;
      }

      if (!navigator.mediaDevices?.getDisplayMedia) {
        setMediaErrors((prev) => ({
          ...prev,
          screen: {
            message: 'Screen sharing APIs are not available in this browser.',
            code: 'NOT_SUPPORTED',
          },
        }));
        setScreenReady(false);
        return false;
      }

      const stream = await navigator.mediaDevices.getDisplayMedia({
        video: true,
        audio: false,
      });

      const [videoTrack] = stream.getVideoTracks();
      if (videoTrack) {
        const settings = videoTrack.getSettings?.() || {};
        const displaySurface = settings.displaySurface || 'unknown';
        if (displaySurface === 'browser' || displaySurface === 'window') {
          emitViolation(
            'screen-scope',
            'Please share your entire screen for proctored monitoring.',
            { displaySurface }
          );
        }

        videoTrack.onmute = () => {
          emitViolation('screen-muted', 'Screen share became unavailable or was switched away.');
        };

        videoTrack.onended = () => {
          emitViolation('screen-share-ended', 'Screen sharing stopped during the exam.');
          if (screenMonitorRef.current) {
            clearInterval(screenMonitorRef.current);
            screenMonitorRef.current = null;
          }
          if (screenVideoElRef.current) {
            screenVideoElRef.current.srcObject = null;
            screenVideoElRef.current = null;
          }
          screenCanvasElRef.current = null;
          screenStreamRef.current = null;
          setScreenReady(false);
          const currentSessionId = existingSessionId || session?.sessionId;
          if (currentSessionId) {
            updateMediaStatus(currentSessionId, {
              screenReady: false,
              reason: 'SCREEN_SHARE_ENDED',
            }).catch(() => {});
          }
          setMediaErrors((prev) => ({
            ...prev,
            screen: {
              message: 'Screen sharing stopped. Please share your screen again.',
              code: 'SCREEN_ENDED',
            },
          }));
        };
      }

      screenStreamRef.current = stream;
      setScreenReady(true);
      setMediaErrors((prev) => ({ ...prev, screen: null }));

      const currentSessionId = existingSessionId || session?.sessionId;
      if (currentSessionId) {
        updateMediaStatus(currentSessionId, {
          screenReady: true,
          reason: 'SCREEN_SHARE_READY',
        }).catch(() => {});
      }
      return true;
    } catch (err) {
      setScreenReady(false);
      const denied = err?.name === 'NotAllowedError' || err?.name === 'PermissionDeniedError';
      setMediaErrors((prev) => ({
        ...prev,
        screen: {
          message: denied
            ? 'Screen sharing permission was denied or the picker was closed. Please allow it and retry.'
            : (err?.message || 'Unable to start screen sharing. Please allow permissions and retry.'),
          code: err?.name || 'SCREEN_ERROR',
        },
      }));
      return false;
    }
  }, [emitViolation, existingSessionId, session]);

  const stopWebcam = useCallback(() => {
    stopAudioMonitor();
    streamRef.current?.getTracks().forEach((t) => t.stop());
    streamRef.current = null;
    setWebcamReady(false);
  }, [stopAudioMonitor]);

  const stopScreenShare = useCallback(() => {
    if (screenMonitorRef.current) {
      clearInterval(screenMonitorRef.current);
      screenMonitorRef.current = null;
    }
    if (screenVideoElRef.current) {
      screenVideoElRef.current.srcObject = null;
      screenVideoElRef.current = null;
    }
    screenCanvasElRef.current = null;
    lastScreenFingerprintRef.current = null;
    staleScreenCountRef.current = 0;
    blackScreenCountRef.current = 0;

    screenStreamRef.current?.getTracks().forEach((t) => t.stop());
    screenStreamRef.current = null;
    setScreenReady(false);
  }, []);

  const startScreenMonitor = useCallback(() => {
    if (screenMonitorRef.current) clearInterval(screenMonitorRef.current);

    const stream = screenStreamRef.current;
    const [track] = stream?.getVideoTracks?.() || [];
    if (!stream || !track) return;

    if (!screenVideoElRef.current) {
      const video = document.createElement('video');
      video.autoplay = true;
      video.muted = true;
      video.playsInline = true;
      video.srcObject = stream;
      screenVideoElRef.current = video;
      video.play().catch(() => {});
    }

    if (!screenCanvasElRef.current) {
      const canvas = document.createElement('canvas');
      canvas.width = 96;
      canvas.height = 54;
      screenCanvasElRef.current = canvas;
    }

    screenMonitorRef.current = setInterval(() => {
      const screenTrack = screenStreamRef.current?.getVideoTracks?.()[0];
      if (!screenTrack) {
        emitViolation('screen-track-missing', 'Screen sharing track is missing.');
        return;
      }

      if (screenTrack.readyState !== 'live') {
        emitViolation('screen-track-ended', 'Screen sharing track is no longer live.');
        return;
      }

      if (screenTrack.muted) {
        emitViolation('screen-muted', 'Screen sharing track is muted.');
      }

      const settings = screenTrack.getSettings?.() || {};
      const displaySurface = settings.displaySurface || 'unknown';
      if (displaySurface === 'browser' || displaySurface === 'window') {
        emitViolation(
          'screen-scope',
          'Screen share is not set to full monitor. Please share the entire screen.',
          { displaySurface }
        );
      }

      const video = screenVideoElRef.current;
      const canvas = screenCanvasElRef.current;
      if (!video || !canvas || video.readyState < 2) return;

      const ctx = canvas.getContext('2d', { willReadFrequently: true });
      if (!ctx) return;
      ctx.drawImage(video, 0, 0, canvas.width, canvas.height);

      const now = Date.now();
      const currentSessionId = existingSessionId || session?.sessionId;
      if (currentSessionId && now - lastScreenMediaSyncAtRef.current >= SCREEN_FRAME_SYNC_INTERVAL_MS) {
        if (screenSyncInFlightRef.current) {
          return;
        }
        lastScreenMediaSyncAtRef.current = now;
        screenSyncInFlightRef.current = true;
        const screenFrameBase64 = canvas.toDataURL('image/jpeg', 0.5).split(',')[1];
        updateMediaStatus(currentSessionId, {
          screenReady: true,
          screenFrameBase64,
          reason: 'SCREEN_FRAME_SYNC',
        })
          .catch(() => {})
          .finally(() => {
            screenSyncInFlightRef.current = false;
          });
      }

      const imageData = ctx.getImageData(0, 0, canvas.width, canvas.height).data;
      let brightnessSum = 0;
      let hash = 0;
      for (let i = 0; i < imageData.length; i += 16) {
        const r = imageData[i];
        const g = imageData[i + 1];
        const b = imageData[i + 2];
        const gray = (r + g + b) / 3;
        brightnessSum += gray;
        hash = ((hash << 5) - hash + Math.round(gray)) | 0;
      }

      const sampleCount = Math.max(1, Math.floor(imageData.length / 16));
      const avgBrightness = brightnessSum / sampleCount;
      const fingerprint = `${hash}`;

      if (avgBrightness <= SCREEN_BLACK_THRESHOLD) {
        blackScreenCountRef.current += 1;
        if (blackScreenCountRef.current >= SCREEN_BLACK_CONSECUTIVE_LIMIT) {
          emitViolation('black-screen', 'Black or hidden screen detected in shared display.');
        }
      } else {
        blackScreenCountRef.current = 0;
      }

      if (lastScreenFingerprintRef.current === fingerprint) {
        staleScreenCountRef.current += 1;
        if (staleScreenCountRef.current >= SCREEN_FREEZE_CONSECUTIVE_LIMIT) {
          emitViolation('screen-freeze', 'Potential screen freeze detected in shared display.');
        }
      } else {
        staleScreenCountRef.current = 0;
        lastScreenFingerprintRef.current = fingerprint;
      }
    }, SCREEN_MONITOR_INTERVAL_MS);
  }, [emitViolation, existingSessionId, session]);

  const captureFrame = useCallback(() => {
    const video = videoRef.current;
    const canvas = canvasRef.current;
    if (!video || !canvas || video.readyState < 2) return null;

    canvas.width = video.videoWidth;
    canvas.height = video.videoHeight;
    const ctx = canvas.getContext('2d');
    ctx.drawImage(video, 0, 0);
    return canvas.toDataURL('image/jpeg', 0.5).split(',')[1];
  }, []);

  const captureFaceWithRetry = useCallback(async () => {
    for (let attempt = 0; attempt < FACE_CAPTURE_MAX_ATTEMPTS; attempt += 1) {
      const frame = captureFrame();
      if (frame) return frame;
      await new Promise((resolve) => setTimeout(resolve, FACE_CAPTURE_RETRY_DELAY_MS));
    }
    return null;
  }, [captureFrame]);

  const startAnalysisLoop = useCallback(
    (sid, token) => {
      if (intervalRef.current) clearInterval(intervalRef.current);
      if (heartbeatRef.current) clearInterval(heartbeatRef.current);

      intervalRef.current = setInterval(async () => {
        if (analysisInFlightRef.current) return;
        const frame = captureFrame();
        if (!frame) return;

        frameCounterRef.current += 1;
        analysisInFlightRef.current = true;
        try {
          const clientTimestamp = Date.now();
          const result = await analyzeFrame(
            sid,
            token,
            frame,
            `frame-${frameCounterRef.current}`,
            clientTimestamp
          );

          const violations = Array.isArray(result?.violations) ? result.violations : [];
          violations.forEach((violation) => {
            const violationType =
              violation?.violationType ||
              violation?.violation ||
              'UNKNOWN_VIOLATION';
            const message = violation?.details || `${violationType} detected by AI proctoring`;
            emitViolation(violationType, message, {
              severity: violation?.severity,
              confidence: violation?.confidence,
              frameId: violation?.frameId,
              detectedAt: violation?.timestamp,
            });
          });
          consecutiveAnalysisFailuresRef.current = 0;
        } catch {
          consecutiveAnalysisFailuresRef.current += 1;
          if (consecutiveAnalysisFailuresRef.current >= ANALYSIS_FAILURE_WARNING_THRESHOLD) {
            onWarning?.({
              event: 'WARNING',
              warningType: 'AI_SERVICE_UNAVAILABLE',
              message: 'AI monitoring is reconnecting. Your exam remains active.',
              timestamp: new Date().toISOString(),
            });
            consecutiveAnalysisFailuresRef.current = 0;
          }
        } finally {
          analysisInFlightRef.current = false;
        }
      }, CAPTURE_INTERVAL_MS);

      heartbeatRef.current = setInterval(async () => {
        try {
          await heartbeat(sid, token, {
            clientTimestamp: Date.now(),
            networkState: 'OK',
            deviceState: 'ACTIVE',
          });
        } catch {
          // ignore heartbeat failures
        }
      }, HEARTBEAT_INTERVAL_MS);

      startAudioMonitor(sid, token);
    },
    [captureFrame, emitViolation, onWarning, startAudioMonitor]
  );

  const stopAnalysisLoop = useCallback(() => {
    if (intervalRef.current) {
      clearInterval(intervalRef.current);
      intervalRef.current = null;
    }
    if (heartbeatRef.current) {
      clearInterval(heartbeatRef.current);
      heartbeatRef.current = null;
    }
    stopAudioMonitor();
  }, [stopAudioMonitor]);

  const startSession = useCallback(async () => {
    if (!assessmentId) return false;
    setStatus('STARTING');
    setMediaErrors({ webcam: null, screen: null });
    setIdentityVerification({
      verified: false,
      confidence: null,
      threshold: null,
    });

    try {
      const camOk = await initWebcam();
      if (!camOk) {
        setStatus('WEBCAM_DENIED');
        return false;
      }

      const screenOk = await initScreenShare();
      if (!screenOk) {
        stopWebcam();
        setStatus('MEDIA_SETUP_REQUIRED');
        return false;
      }
      startScreenMonitor();

      let data;
      try {
        data = await startProctoringSession(assessmentId, {
          studentId,
          webcamReady: true,
          screenReady: true,
        });
      } catch (startErr) {
        const statusCode = startErr?.response?.status;

        // Recover from race/duplication errors by reusing the student's active session.
        if (statusCode === 400 || statusCode === 409) {
          const existing = await getMyActiveSession(assessmentId);
          if (existing?.sessionId) {
            data = {
              sessionId: existing.sessionId,
              status: existing.status || 'PENDING_APPROVAL',
              assessmentId: existing.assessmentId,
              studentId: existing.studentId,
              startedAt: existing.startedAt,
            };
          } else {
            throw startErr;
          }
        } else {
          throw startErr;
        }
      }

      setSession(data);
      setStatus(data.status || 'PENDING_APPROVAL');

      await updateMediaStatus(data.sessionId, {
        webcamReady: true,
        screenReady: true,
        reason: 'INITIAL_SETUP_COMPLETE',
      });

      await new Promise((r) => setTimeout(r, 1000));
      const face = await captureFaceWithRetry();
      if (!face) {
        setStatus('IDENTITY_CHECK_FAILED');
        setMediaErrors((prev) => ({
          ...prev,
          webcam: {
            message: 'Unable to capture a clear face frame. Ensure your face is visible and retry setup.',
            code: 'FACE_CAPTURE_FAILED',
          },
        }));
        return false;
      }

      const registration = await registerFace(data.sessionId, face);
      const confidence = Number(registration?.faceConfidence ?? registration?.confidence);
      const threshold = Number(registration?.confidenceThreshold ?? registration?.threshold);
      const confidenceOk = Number.isFinite(confidence) && Number.isFinite(threshold)
        ? confidence >= threshold
        : false;
      const verified = Boolean(registration?.identityVerified) || confidenceOk;

      setIdentityVerification({
        verified,
        confidence: Number.isFinite(confidence) ? confidence : null,
        threshold: Number.isFinite(threshold) ? threshold : null,
      });

      if (!verified) {
        setStatus('IDENTITY_CHECK_FAILED');
        setMediaErrors((prev) => ({
          ...prev,
          webcam: {
            message: 'Identity verification confidence is below the required threshold. Please retry with better lighting.',
            code: 'IDENTITY_CHECK_FAILED',
          },
        }));
        return false;
      }
      return true;
    } catch (err) {
      console.error('Failed to start proctoring session:', err);
      const apiMessage = extractApiErrorMessage(err, 'Failed to start proctoring setup. Please retry.');
      if (/Identity verification confidence/i.test(apiMessage)) {
        setStatus('IDENTITY_CHECK_FAILED');
        setMediaErrors((prev) => ({
          ...prev,
          webcam: {
            message: apiMessage,
            code: 'IDENTITY_CHECK_FAILED',
          },
        }));
        return false;
      }

      setMediaErrors((prev) => ({
        ...prev,
        webcam: {
          message: apiMessage,
          code: err?.response?.status ? `HTTP_${err.response.status}` : 'SETUP_START_FAILED',
        },
      }));
      setStatus('ERROR');
      return false;
    }
  }, [assessmentId, studentId, initWebcam, initScreenShare, startScreenMonitor, captureFaceWithRetry, stopWebcam]);

  const startExamSession = useCallback(async () => {
    if (startExamInFlightRef.current) return false;
    startExamInFlightRef.current = true;

    try {
      const targetSessionId = existingSessionId || session?.sessionId;

      if (!targetSessionId) {
        return startSession();
      }

      const camOk = webcamReady || (await initWebcam());
      const screenOk = screenReady || (await initScreenShare());
      if (!camOk || !screenOk) {
        setStatus('MEDIA_SETUP_REQUIRED');
        return false;
      }
      startScreenMonitor();

      if (sessionToken) {
        return true;
      }

      const data = await startApprovedSession(targetSessionId);
      setSession((prev) => prev || { sessionId: targetSessionId });
      setSessionToken(data.sessionToken);
      setStatus(data.status || 'IN_PROGRESS');
      startAnalysisLoop(targetSessionId, data.sessionToken);
      return true;
    } catch (err) {
      const apiMessage = extractApiErrorMessage(err, 'Failed to start exam session. Please retry.');
      setMediaErrors((prev) => ({
        ...prev,
        webcam: {
          message: apiMessage,
          code: err?.response?.status ? `HTTP_${err.response.status}` : 'EXAM_START_FAILED',
        },
      }));
      setStatus('ERROR');
      return false;
    } finally {
      startExamInFlightRef.current = false;
    }
  }, [
    existingSessionId,
    session,
    startSession,
    webcamReady,
    screenReady,
    initWebcam,
    initScreenShare,
    sessionToken,
    startAnalysisLoop,
    startScreenMonitor,
  ]);

  const endSession = useCallback(async () => {
    stopAnalysisLoop();
    stopWebcam();
    stopScreenShare();
    if (session?.sessionId) {
      try {
        await endProctoringSession(session.sessionId);
      } catch {
        // ignore
      }
    }
    setStatus('ENDED');
    setSession(null);
    setSessionToken(null);
  }, [session, stopAnalysisLoop, stopWebcam, stopScreenShare]);

  useEffect(() => {
    if (status !== 'PENDING_APPROVAL' || !sessionId) return;

    const poll = setInterval(async () => {
      try {
        const data = await getSessionStatus(sessionId);
        if (data.status !== 'PENDING_APPROVAL') {
          setStatus(data.status);
          onStatusChange?.(data);
        }
      } catch {
        // ignore
      }
    }, 5000);

    return () => clearInterval(poll);
  }, [status, sessionId, onStatusChange]);

  useEffect(() => {
    if (!existingSessionId || !enabled) return;

    let cancelled = false;

    const resumeSession = async () => {
      setSession({ sessionId: existingSessionId });

      try {
        const data = await getSessionStatus(existingSessionId);
        if (cancelled) return;

        // getDisplayMedia must be called from a user gesture in most browsers,
        // so we intentionally do not auto-request media during resume.
        if (webcamReady && screenReady) {
          setStatus(data?.status || 'APPROVED');
        } else {
          setStatus('MEDIA_SETUP_REQUIRED');
        }
      } catch {
        if (!cancelled) {
          setStatus('MEDIA_SETUP_REQUIRED');
        }
      }
    };

    resumeSession();

    return () => {
      cancelled = true;
    };
  }, [existingSessionId, enabled, webcamReady, screenReady]);

  useEffect(() => {
    return () => {
      stopAnalysisLoop();
      stopWebcam();
      stopScreenShare();
    };
  }, [stopAnalysisLoop, stopWebcam, stopScreenShare]);

  useEffect(() => {
    const stream = streamRef.current;
    const videoEl = videoRef.current;
    if (!stream || !videoEl) return;

    if (videoEl.srcObject !== stream) {
      videoEl.srcObject = stream;
    }

    videoEl.play?.().catch(() => {});
  }, [webcamReady]);

  const secureContext =
    typeof window === 'undefined'
      ? true
      : window.isSecureContext ||
        window.location.hostname === 'localhost' ||
        window.location.hostname === '127.0.0.1';

  const mediaSupport = useMemo(
    () => ({
      webcam: typeof navigator !== 'undefined' && !!navigator.mediaDevices?.getUserMedia,
      screen: typeof navigator !== 'undefined' && !!navigator.mediaDevices?.getDisplayMedia,
    }),
    []
  );

  const monitoringReady = webcamReady && screenReady && !!(existingSessionId || session?.sessionId);
  const streamHealth = webcamReady && screenReady ? 'HEALTHY' : 'OFFLINE';

  return {
    session,
    status,
    streamHealth,
    webcamReady,
    screenReady,
    monitoringReady,
    secureContext,
    mediaSupport,
    mediaErrors,
    identityVerification,
    startSession,
    startExamSession,
    endSession,
    videoRef,
    canvasRef,
  };
}
