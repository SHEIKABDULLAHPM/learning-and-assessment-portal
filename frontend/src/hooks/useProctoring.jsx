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
import {
  ensureCameraPermission,
  ensureScreenPermission,
  getMediaSessionSnapshot,
  getMediaStreams,
  releaseAllMediaStreams,
  subscribeToMediaSession,
  stopCameraStream,
  stopScreenStream,
} from '../features/proctoring/mediaSessionManager';
import { isAiProctoringEnabled } from '../features/proctoring/proctoringPolicy';
import useWebSocket from './useWebSocket';

const CAPTURE_INTERVAL_MS = 800;
const HEARTBEAT_INTERVAL_MS = 10000;
const SCREEN_MONITOR_INTERVAL_MS = 2000;
const SCREEN_BLACK_THRESHOLD = 8;
const SCREEN_BLACK_CONSECUTIVE_LIMIT = 3;
const SCREEN_FREEZE_CONSECUTIVE_LIMIT = 4;
const SCREEN_TRACK_FAILURE_LIMIT = 2;
const VIOLATION_COOLDOWN_MS = 10000;
const SCREEN_FRAME_SYNC_INTERVAL_MS = 2500;
const FACE_CAPTURE_MAX_ATTEMPTS = 10;
const FACE_CAPTURE_RETRY_DELAY_MS = 200;
const FACE_CAPTURE_BEST_OF = 8;
const FACE_CAPTURE_STABILIZE_DELAY_MS = 800;
const FACE_QUALITY_BRIGHTNESS_MIN = 10;
const FACE_QUALITY_BRIGHTNESS_IDEAL_MIN = 20;
const FACE_QUALITY_BLUR_THRESHOLD = 15;
const FACE_CENTER_TOLERANCE_RATIO = 0.25;
const FACE_MIN_SIZE_RATIO = 0.08;
const ANALYSIS_FAILURE_WARNING_THRESHOLD = 3;
const AUDIO_ANALYSIS_INTERVAL_MS = 2000;
const START_SETUP_ERROR_MESSAGE = 'Failed to start proctoring setup. Please retry.';
const START_EXAM_ERROR_MESSAGE = 'Failed to start exam session. Please retry.';
const DUPLICATE_SESSION_ERROR_REGEX = /already\s+active|already\s+exists|active\s+session|duplicate\s+session/i;

const extractApiErrorMessage = (err, fallback) => {
  const data = err?.response?.data;

  if (typeof data === 'string' && data.trim()) return data;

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

const shouldRecoverFromDuplicateSessionStartError = (statusCode, message) => {
  const duplicateSessionHint = DUPLICATE_SESSION_ERROR_REGEX.test(message || '');
  return statusCode === 409 || (statusCode === 400 && duplicateSessionHint);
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
  existingSessionToken,
  policy,
  onViolation,
  onWarning,
  onStatusChange,
} = {}) {
  const initialSharedMedia = getMediaSessionSnapshot();
  const [session, setSession] = useState(() => {
    const saved = typeof sessionStorage !== 'undefined' ? sessionStorage.getItem('proctoring_session') : null;
    return saved ? JSON.parse(saved) : null;
  });
  const [status, setStatus] = useState('IDLE');
  const [sessionToken, setSessionToken] = useState(() => {
    return typeof sessionStorage !== 'undefined' ? sessionStorage.getItem('proctoring_session_token') : null;
  });
  const [runtimePolicy, setRuntimePolicy] = useState(null);
  const [webcamReady, setWebcamReady] = useState(
    Boolean(initialSharedMedia?.webcam?.stream && initialSharedMedia.webcam.status === 'ready')
  );
  const [screenReady, setScreenReady] = useState(
    Boolean(initialSharedMedia?.screen?.stream && initialSharedMedia.screen.status === 'ready')
  );
  const [identityVerification, setIdentityVerification] = useState({
    verified: false,
    confidence: null,
    threshold: null,
  });
  const [mediaErrors, setMediaErrors] = useState({ webcam: null, screen: null });
  const [remainingMinutes, setRemainingMinutes] = useState(null);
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
  const screenTrackFailureCountRef = useRef(0);
  const lastViolationAtRef = useRef({});
  const lastScreenMediaSyncAtRef = useRef(0);
  const analysisInFlightRef = useRef(false);
  const screenSyncInFlightRef = useRef(false);
  const consecutiveAnalysisFailuresRef = useRef(0);
  const audioIntervalRef = useRef(null);
  const audioContextRef = useRef(null);
  const audioAnalyserRef = useRef(null);
  const audioInFlightRef = useRef(false);
  const aiProctoringEnabledRef = useRef(true);
  const audioMonitoringEnabledRef = useRef(true);
  // Stable ref so syncFromSharedMedia can call safeMediaStatusUpdate
  // without creating a forward-reference dependency (avoids TDZ in minified build).
  const safeMediaStatusUpdateRef = useRef(null);

  const effectivePolicy = useMemo(
    () => ({
      aiProctoring: true,
      audioMonitoring: true,
      ...(policy || {}),
      ...(runtimePolicy || {}),
    }),
    [policy, runtimePolicy]
  );
  const aiProctoringEnabled = isAiProctoringEnabled(effectivePolicy);
  // AI mode always requires webcam + screen (AI analysis needs frames).
  // Non-AI mode never requires webcam/screen — they are optional and controlled
  // by the instructor's optionalWebcamRequired / optionalScreenSharingRequired toggles.
  const screenShareRequired = aiProctoringEnabled;
  const webcamRequired = aiProctoringEnabled;

  useEffect(() => {
    aiProctoringEnabledRef.current = aiProctoringEnabled;
    audioMonitoringEnabledRef.current = !!effectivePolicy.audioMonitoring;
  }, [aiProctoringEnabled, effectivePolicy.audioMonitoring]);

  // Stable refs for values consumed inside the media-session subscriber.
  // Using refs avoids re-subscribing every time session/sessionId changes,
  // and avoids the forward-reference (TDZ) issue with safeMediaStatusUpdate.
  const existingSessionIdRef = useRef(existingSessionId);
  const sessionRef = useRef(session);
  useEffect(() => { existingSessionIdRef.current = existingSessionId; }, [existingSessionId]);
  useEffect(() => { sessionRef.current = session; }, [session]);

  useEffect(() => {
    const syncFromSharedMedia = () => {
      const shared = getMediaSessionSnapshot();

      const sharedWebcamTrack = shared.webcam?.stream
        ?.getVideoTracks?.()
        ?.find((track) => track.readyState === 'live');
      if (shared.webcam?.stream && sharedWebcamTrack) {
        streamRef.current = shared.webcam.stream;
        setWebcamReady(true);
        setMediaErrors((prev) => ({ ...prev, webcam: null }));
        if (videoRef.current && videoRef.current.srcObject !== shared.webcam.stream) {
          videoRef.current.srcObject = shared.webcam.stream;
          videoRef.current.play?.().catch(() => {});
        }
      } else if (shared.webcam?.stream && !sharedWebcamTrack) {
        stopCameraStream();
      } else {
        if (streamRef.current) {
          streamRef.current = null;
          setWebcamReady(false);
          if (videoRef.current) {
            videoRef.current.srcObject = null;
          }

          const currentSessionId = existingSessionIdRef.current || sessionRef.current?.sessionId;
          if (currentSessionId && safeMediaStatusUpdateRef.current) {
            safeMediaStatusUpdateRef.current(currentSessionId, {
              webcamReady: false,
              reason: 'WEBCAM_STREAM_ENDED',
            }, {
              context: 'webcam-stream-ended',
              retries: 1,
              suppressWarning: true,
            }).catch(() => {});
          }

          setMediaErrors((prev) => ({
            ...prev,
            webcam: shared.webcam?.error || {
              message: 'Camera stream stopped. Re-enable the camera to continue the assessment.',
              code: 'WEBCAM_ENDED',
            },
          }));
        }
      }

      if (shared.screen?.stream) {
        screenStreamRef.current = shared.screen.stream;
        setScreenReady(true);
        setMediaErrors((prev) => ({ ...prev, screen: null }));
      } else {
        if (screenStreamRef.current) {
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

          const currentSessionId = existingSessionIdRef.current || sessionRef.current?.sessionId;
          if (currentSessionId && safeMediaStatusUpdateRef.current) {
            safeMediaStatusUpdateRef.current(currentSessionId, {
              screenReady: false,
              reason: 'SCREEN_SHARE_ENDED',
            }, {
              context: 'screen-share-ended',
              retries: 1,
              suppressWarning: true,
            }).catch(() => {});
          }

          setMediaErrors((prev) => ({
            ...prev,
            screen: shared.screen?.error || {
              message: 'Screen sharing stopped. Please share your screen again.',
              code: 'SCREEN_ENDED',
            },
          }));
        }
      }
    };

    syncFromSharedMedia();
    return subscribeToMediaSession(syncFromSharedMedia);
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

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
      if (!aiProctoringEnabledRef.current || !audioMonitoringEnabledRef.current) return;
      if (!streamRef.current || !token || !sid) return;

      // Check stream has audio tracks before attempting audio monitor
      const hasAudio = streamRef.current.getAudioTracks?.()?.length > 0;
      if (!hasAudio) return;

      stopAudioMonitor();

      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      if (!AudioCtx) return;

      try {
        const audioContext = new AudioCtx();
        const source = audioContext.createMediaStreamSource(streamRef.current);
        const analyser = audioContext.createAnalyser();
        analyser.fftSize = 8192;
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

  const safeMediaStatusUpdate = useCallback(
    async (sid, payload, options = {}) => {
      const {
        context = 'media-status-sync',
        retries = 2,
        suppressWarning = false,
        token,
      } = options;

      if (!sid) {
        console.warn(`[proctoring] Skipping ${context}: missing sessionId`, { payload });
        return null;
      }

      let lastError;
      for (let attempt = 1; attempt <= retries; attempt += 1) {
        try {
          const effectiveToken = token || sessionToken;
          return await updateMediaStatus(sid, payload, effectiveToken);
        } catch (err) {
          lastError = err;
          const statusCode = err?.response?.status;
          const message = extractApiErrorMessage(err, 'Unable to sync media status');
          console.warn(`[proctoring] ${context} failed (attempt ${attempt}/${retries})`, {
            sessionId: sid,
            statusCode,
            message,
          });
          if (attempt < retries) {
            await new Promise((resolve) => setTimeout(resolve, 250 * attempt));
          }
        }
      }

      if (!suppressWarning) {
        const userMessage = extractApiErrorMessage(
          lastError,
          'Temporary setup sync issue detected. You can continue setup and retry if needed.'
        );
        onWarning?.({
          event: 'WARNING',
          warningType: 'MEDIA_SYNC_FAILED',
          message: userMessage,
          timestamp: new Date().toISOString(),
          details: { context },
        });
      }
      return null;
    },
    [onWarning, sessionToken]
  );

  // Use existingSessionToken if provided (from ProctoringSetupPage)
  useEffect(() => {
    if (existingSessionToken && !sessionToken) {
      setSessionToken(existingSessionToken);
      try { sessionStorage.setItem('proctoring_session_token', existingSessionToken); } catch {}
    }
  }, [existingSessionToken, sessionToken]);

  // Keep the stable ref up-to-date after every render so syncFromSharedMedia
  // (which runs in a subscription callback) always calls the latest version.
  safeMediaStatusUpdateRef.current = safeMediaStatusUpdate;

  const sessionId = session?.sessionId;

  const handleWsMessage = useCallback(
    (data) => {
      const event = String(data?.event || data?.eventType || data?.legacyEvent || '').toUpperCase();
      const incomingPolicy = data?.policy && typeof data.policy === 'object'
        ? data.policy
        : {
            aiProctoring: data?.aiProctoring,
            audioMonitoring: data?.audioMonitoring,
            faceDetectionEnabled: data?.faceDetectionEnabled,
            multipleFaceDetection: data?.multipleFaceDetection,
            tabSwitchDetectionEnabled: data?.tabSwitchDetectionEnabled,
            clipboardMonitoring: data?.clipboardMonitoring,
            policyVersion: data?.policyVersion,
          };

      if (incomingPolicy && Object.values(incomingPolicy).some((v) => v !== undefined)) {
        setRuntimePolicy((prev) => ({ ...prev, ...incomingPolicy }));
      }

      if (event === 'AI_MONITORING_ENABLED' || event === 'AI_MONITORING_DISABLED') {
        if (event === 'AI_MONITORING_DISABLED') {
          stopAudioMonitor();
        }
        onStatusChange?.(data);
        return;
      }

      if (event === 'WARNING') {
        onWarning?.(data);
      } else if (event === 'VIOLATION' || event === 'VIOLATION_DETECTED') {
        onViolation?.(data);
      } else if (data.status) {
        setStatus(data.status);
        onStatusChange?.(data);
      }
    },
    [onViolation, onWarning, onStatusChange, stopAudioMonitor]
  );

  useWebSocket({
    enabled: !!sessionId,
    subscriptions: sessionId
      ? [{ destination: `/topic/proctoring/session/${sessionId}/status`, callback: handleWsMessage }]
      : [],
  });

  const initWebcam = useCallback(async () => {
    try {
      const shared = getMediaStreams();
      const sharedTrack = shared.webcam?.getVideoTracks?.()?.find((track) => track.readyState === 'live');
      if (shared.webcam && sharedTrack) {
        streamRef.current = shared.webcam;
        if (videoRef.current) {
          videoRef.current.srcObject = shared.webcam;
          videoRef.current.play?.().catch(() => {});
        }
        setWebcamReady(true);
        setMediaErrors((prev) => ({ ...prev, webcam: null }));
        return true;
      }
      if (shared.webcam && !sharedTrack) {
        stopCameraStream();
      }

      const result = await ensureCameraPermission();
      if (!result.ok || !result.stream) {
        setWebcamReady(false);
        setMediaErrors((prev) => ({
          ...prev,
          webcam: result.error || {
            message: 'Unable to access camera. Please allow permissions and retry.',
            code: 'WEBCAM_ERROR',
          },
        }));
        return false;
      }

      streamRef.current = result.stream;
      if (videoRef.current) {
        videoRef.current.srcObject = result.stream;
        videoRef.current.play?.().catch(() => {});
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

      const shared = getMediaStreams();
      const sharedTrack = shared.screen?.getVideoTracks?.()?.find((track) => track.readyState === 'live');
      if (shared.screen && sharedTrack) {
        screenStreamRef.current = shared.screen;
        setScreenReady(true);
        setMediaErrors((prev) => ({ ...prev, screen: null }));
        const currentSessionId = existingSessionId || session?.sessionId;
        if (currentSessionId) {
          safeMediaStatusUpdate(currentSessionId, {
            screenReady: true,
            reason: 'SCREEN_SHARE_READY',
          }, {
            context: 'screen-share-ready',
            retries: 2,
          }).catch(() => {});
        }
        return true;
      }
      if (shared.screen && !sharedTrack) {
        stopScreenStream();
      }

      const result = await ensureScreenPermission();
      if (!result.ok || !result.stream) {
        setScreenReady(false);
        setMediaErrors((prev) => ({
          ...prev,
          screen: result.error || {
            message: 'Unable to start screen sharing. Please allow permissions and retry.',
            code: 'SCREEN_ERROR',
          },
        }));
        return false;
      }

      const stream = result.stream;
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

        const priorMute = videoTrack.onmute;
        const priorEnded = videoTrack.onended;

        videoTrack.onmute = () => {
          priorMute?.();
          emitViolation('screen-muted', 'Screen share became unavailable or was switched away.');
        };

        videoTrack.onended = () => {
          priorEnded?.();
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
            safeMediaStatusUpdate(currentSessionId, {
              screenReady: false,
              reason: 'SCREEN_SHARE_ENDED',
            }, {
              context: 'screen-share-ended',
              retries: 1,
              suppressWarning: true,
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
        safeMediaStatusUpdate(currentSessionId, {
          screenReady: true,
          reason: 'SCREEN_SHARE_READY',
        }, {
          context: 'screen-share-ready',
          retries: 2,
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
  }, [emitViolation, existingSessionId, safeMediaStatusUpdate, session]);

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
    } else if (screenVideoElRef.current.srcObject !== stream) {
      screenVideoElRef.current.srcObject = stream;
      screenVideoElRef.current.play().catch(() => {});
    }

    if (!screenCanvasElRef.current) {
      const canvas = document.createElement('canvas');
      canvas.width = 96;
      canvas.height = 54;
      screenCanvasElRef.current = canvas;
    }

    const handleScreenTrackFailure = (message, code) => {
      screenTrackFailureCountRef.current += 1;
      if (screenTrackFailureCountRef.current < SCREEN_TRACK_FAILURE_LIMIT) {
        return;
      }

      screenTrackFailureCountRef.current = 0;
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
      screenStreamRef.current = null;
      setScreenReady(false);
      setMediaErrors((prev) => ({
        ...prev,
        screen: {
          message,
          code,
        },
      }));

      const currentSessionId = existingSessionIdRef.current || sessionRef.current?.sessionId;
      const safeUpdate = safeMediaStatusUpdateRef.current;
      if (currentSessionId && safeUpdate) {
        safeUpdate(currentSessionId, { screenReady: false }, {
          context: 'screen-track-failed',
          retries: 1,
          suppressWarning: true,
        }).catch(() => {});
      }
    };

    screenMonitorRef.current = setInterval(() => {
      const screenTrack = screenStreamRef.current?.getVideoTracks?.()[0];
      if (!screenTrack) {
        handleScreenTrackFailure('Screen sharing track is missing. Please re-share your screen.', 'SCREEN_TRACK_MISSING');
        return;
      }

      if (screenTrack.readyState !== 'live') {
        handleScreenTrackFailure('Screen sharing track ended. Please re-share your screen.', 'SCREEN_TRACK_ENDED');
        return;
      }

      screenTrackFailureCountRef.current = 0;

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
      const currentSessionId = existingSessionIdRef.current || sessionRef.current?.sessionId;
      const safeUpdate = safeMediaStatusUpdateRef.current;
      if (currentSessionId && safeUpdate && now - lastScreenMediaSyncAtRef.current >= SCREEN_FRAME_SYNC_INTERVAL_MS) {
        if (screenSyncInFlightRef.current) {
          return;
        }
        lastScreenMediaSyncAtRef.current = now;
        screenSyncInFlightRef.current = true;
        const screenFrameBase64 = canvas.toDataURL('image/jpeg', 0.9).split(',')[1];
        safeUpdate(currentSessionId, {
          screenReady: true,
          screenFrameBase64,
          reason: 'SCREEN_FRAME_SYNC',
        }, {
          context: 'screen-frame-sync',
          retries: 1,
          suppressWarning: true,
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
  }, [emitViolation]);

  const captureFrame = useCallback(() => {
    const video = videoRef.current;
    const canvas = canvasRef.current;
    if (!video || !canvas || video.readyState < 2) return null;

    canvas.width = video.videoWidth;
    canvas.height = video.videoHeight;
    const ctx = canvas.getContext('2d');
    ctx.drawImage(video, 0, 0);
    return canvas.toDataURL('image/jpeg', 0.9).split(',')[1];
  }, []);

  const assessFrameQuality = useCallback((v, c) => {
    const video = v || videoRef.current;
    const qualityCanvas = c || canvasRef.current;
    if (!video || !qualityCanvas || video.readyState < 2) {
      return Promise.resolve({
        ok: false, brightness: 0, centerBrightness: 0, sharpness: 0,
        issues: [{ code: 'FRAME_PROCESSING_ERROR', message: 'Camera stream not ready.' }],
      });
    }

    qualityCanvas.width = video.videoWidth;
    qualityCanvas.height = video.videoHeight;
    const ctx = qualityCanvas.getContext('2d');
    ctx.drawImage(video, 0, 0);
    const imageData = ctx.getImageData(0, 0, qualityCanvas.width, qualityCanvas.height);
    const data = imageData.data;
    const w = qualityCanvas.width;
    const h = qualityCanvas.height;

    let totalBrightness = 0;
    let totalSamples = 0;
    let laplacianSum = 0;
    let laplacianSamples = 0;
    const centerX = w / 2;
    const centerY = h / 2;

    for (let y = 1; y < h - 1; y += 2) {
      for (let x = 1; x < w - 1; x += 2) {
        const idx = (y * w + x) * 4;
        const gray = (data[idx] + data[idx + 1] + data[idx + 2]) / 3;
        totalBrightness += gray;
        totalSamples++;

        const lap =
          Math.abs(gray - ((data[((y - 1) * w + x) * 4] + data[((y - 1) * w + x) * 4 + 1] + data[((y - 1) * w + x) * 4 + 2]) / 3)) +
          Math.abs(gray - ((data[((y + 1) * w + x) * 4] + data[((y + 1) * w + x) * 4 + 1] + data[((y + 1) * w + x) * 4 + 2]) / 3)) +
          Math.abs(gray - ((data[(y * w + (x - 1)) * 4] + data[(y * w + (x - 1)) * 4 + 1] + data[(y * w + (x - 1)) * 4 + 2]) / 3)) +
          Math.abs(gray - ((data[(y * w + (x + 1)) * 4] + data[(y * w + (x + 1)) * 4 + 1] + data[(y * w + (x + 1)) * 4 + 2]) / 3));
        laplacianSum += lap;
        laplacianSamples++;
      }
    }

    const avgBrightness = totalBrightness / totalSamples;
    const laplacianVariance = laplacianSum / Math.max(1, laplacianSamples);
    const brightnessOk = avgBrightness >= FACE_QUALITY_BRIGHTNESS_MIN;
    const brightnessIdeal = avgBrightness >= FACE_QUALITY_BRIGHTNESS_IDEAL_MIN;
    const sharpEnough = laplacianVariance > FACE_QUALITY_BLUR_THRESHOLD;

    const cx = Math.max(0, Math.round(centerX - Math.min(w, h) * 0.35 / 2));
    const cy = Math.max(0, Math.round(centerY - Math.min(w, h) * 0.35 / 2));
    const cw = Math.round(Math.min(Math.min(w, h) * 0.35, w - cx));
    const cH = Math.round(Math.min(Math.min(w, h) * 0.35, h - cy));
    let centerBrightnessSum = 0;
    let centerSamples = 0;
    for (let y = cy; y < cy + cH && y < h; y += 2) {
      for (let x = cx; x < cx + cw && x < w; x += 2) {
        const idx = (y * w + x) * 4;
        centerBrightnessSum += (data[idx] + data[idx + 1] + data[idx + 2]) / 3;
        centerSamples++;
      }
    }
    const centerBrightness = centerBrightnessSum / Math.max(1, centerSamples);

    const issues = [];
    if (!brightnessOk) issues.push({ code: 'POOR_LIGHTING', message: 'Lighting is too dark. Face a light source and ensure your face is well-lit.' });
    else if (!brightnessIdeal) issues.push({ code: 'LOW_LIGHTING', message: 'Lighting could be better. Try facing a window or bright light.' });
    if (!sharpEnough) issues.push({ code: 'BLURRY_IMAGE', message: 'Camera image is blurry. Ensure you are not moving and the camera is in focus.' });

    return Promise.resolve({
      ok: brightnessOk && sharpEnough,
      brightness: avgBrightness,
      centerBrightness,
      sharpness: laplacianVariance,
      issues,
    });
  }, []);

  const captureBestFaceFrame = useCallback(async () => {
    let bestFrame = null;
    let bestScore = -1;
    let bestQuality = null;

    for (let attempt = 0; attempt < FACE_CAPTURE_BEST_OF; attempt++) {
      const quality = await assessFrameQuality();
      const frame = captureFrame();
      if (frame) {
        const centerWeight = quality.centerBrightness > 40 ? 1.5 : 0.5;
        const brightnessScore = Math.min(Math.max(quality.brightness, 0) / 100, 1) * 35;
        const sharpnessScore = Math.min(Math.max(quality.sharpness, 0) / 50, 1) * 35;
        const centerScore = Math.min(Math.max(quality.centerBrightness, 0) / 100, 1) * 15;
        const baseScore = brightnessScore + sharpnessScore + centerScore;
        const score = quality.ok ? baseScore + 15 : baseScore * centerWeight;

        if (score > bestScore) {
          bestScore = score;
          bestFrame = frame;
          bestQuality = quality;
        }
      }
      if (attempt < FACE_CAPTURE_BEST_OF - 1) {
        await new Promise((r) => setTimeout(r, 250));
      }
    }

    return { frame: bestFrame, quality: bestQuality, score: bestScore };
  }, [captureFrame, assessFrameQuality]);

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

        if (!aiProctoringEnabledRef.current) {
          return;
        }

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
          if (aiProctoringEnabledRef.current) {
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
          }
        } finally {
          analysisInFlightRef.current = false;
        }
      }, CAPTURE_INTERVAL_MS);

      let heartbeatFailCount = 0;
      heartbeatRef.current = setInterval(async () => {
        const online = typeof navigator === 'undefined' ? true : navigator.onLine !== false;
        if (!online) {
          heartbeatFailCount += 1;
          if (heartbeatFailCount >= 3) {
            onWarning?.({
              event: 'WARNING',
              warningType: 'NETWORK_UNSTABLE',
              message: 'Network connection appears unstable. Your exam remains active.',
              timestamp: new Date().toISOString(),
            });
          }
          return;
        }
        try {
          await heartbeat(sid, token, {
            clientTimestamp: Date.now(),
            networkState: 'OK',
            deviceState: 'ACTIVE',
          });
          heartbeatFailCount = 0;
        } catch {
          heartbeatFailCount += 1;
          if (heartbeatFailCount >= 3) {
            onWarning?.({
              event: 'WARNING',
              warningType: 'NETWORK_UNSTABLE',
              message: 'Network connection appears unstable. Your exam remains active.',
              timestamp: new Date().toISOString(),
            });
          }
        }
      }, HEARTBEAT_INTERVAL_MS);

      if (aiProctoringEnabledRef.current && audioMonitoringEnabledRef.current) {
        startAudioMonitor(sid, token);
      }
    },
    [captureFrame, emitViolation, onWarning, startAudioMonitor]
  );

  useEffect(() => {
    const sid = existingSessionId || session?.sessionId;
    if (!sid || !sessionToken) return;

    if (aiProctoringEnabled && effectivePolicy.audioMonitoring && streamRef.current) {
      if (!audioIntervalRef.current) {
        startAudioMonitor(sid, sessionToken);
      }
      return;
    }

    stopAudioMonitor();
  }, [
    aiProctoringEnabled,
    effectivePolicy.audioMonitoring,
    existingSessionId,
    session?.sessionId,
    sessionToken,
    startAudioMonitor,
    stopAudioMonitor,
  ]);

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

  const buildDeviceContext = useCallback(() => {
    if (typeof window === 'undefined') {
      return {
        deviceHash: null,
        userAgent: null,
        platform: null,
        screenResolution: null,
        timezone: null,
      };
    }

    const userAgent = window.navigator?.userAgent || null;
    const platform = window.navigator?.platform || null;
    const screenResolution = window.screen
      ? `${window.screen.width || 0}x${window.screen.height || 0}`
      : null;
    const timezone = Intl.DateTimeFormat?.().resolvedOptions?.().timeZone || null;

    const raw = [
      userAgent || '',
      platform || '',
      screenResolution || '',
      timezone || '',
      String(window.devicePixelRatio || ''),
      String(window.navigator?.hardwareConcurrency || ''),
      String(window.navigator?.language || ''),
    ].join('|');

    let hash = 0;
    for (let i = 0; i < raw.length; i += 1) {
      hash = ((hash << 5) - hash + raw.charCodeAt(i)) | 0;
    }

    return {
      deviceHash: `dv-${Math.abs(hash)}`,
      userAgent,
      platform,
      screenResolution,
      timezone,
    };
  }, []);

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
      if (!aiProctoringEnabled) {
        let nonAiCamReady = false;
        let nonAiScreenReady = false;
        const webcamOptional = effectivePolicy?.optionalWebcamRequired === true;
        const screenOptional = effectivePolicy?.optionalScreenSharingRequired === true;

        if (webcamOptional) {
          nonAiCamReady = await initWebcam();
          // optional — proceed even if denied
        }
        if (screenOptional) {
          nonAiScreenReady = await initScreenShare();
          // optional — proceed even if denied
        }

        const data = await startProctoringSession(assessmentId, {
          studentId,
          webcamReady: nonAiCamReady,
          screenReady: nonAiScreenReady,
          ...buildDeviceContext(),
        });
        setSession(data);
        try { sessionStorage.setItem('proctoring_session', JSON.stringify(data)); } catch {}
        setStatus(data.status || 'APPROVED');
        return true;
      }

      if (webcamRequired) {
        const camOk = await initWebcam();
        if (!camOk) {
          setStatus('WEBCAM_DENIED');
          return false;
        }
      }

      if (screenShareRequired) {
        const screenOk = await initScreenShare();
        if (!screenOk) {
          releaseAllMediaStreams();
          stopWebcam();
          setStatus('MEDIA_SETUP_REQUIRED');
          return false;
        }
      }
      startScreenMonitor();

      let data;
      try {
        data = await startProctoringSession(assessmentId, {
          studentId,
          webcamReady: true,
          screenReady: true,
          ...buildDeviceContext(),
        });
      } catch (startErr) {
        const statusCode = startErr?.response?.status;
        const startErrMessage = extractApiErrorMessage(startErr, START_SETUP_ERROR_MESSAGE);

        if (shouldRecoverFromDuplicateSessionStartError(statusCode, startErrMessage)) {
          try {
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
          } catch {
            throw startErr;
          }
        } else {
          throw startErr;
        }
      }

      setSession(data);
      try { sessionStorage.setItem('proctoring_session', JSON.stringify(data)); } catch {}
      setStatus(data.status || 'PENDING_APPROVAL');

      await safeMediaStatusUpdate(data.sessionId, {
        webcamReady: true,
        screenReady: true,
        reason: 'INITIAL_SETUP_COMPLETE',
      }, {
        context: 'initial-setup-complete',
        retries: 2,
      });

      // Allow camera auto-exposure and autofocus to settle before capturing
      await new Promise((r) => setTimeout(r, FACE_CAPTURE_STABILIZE_DELAY_MS));

      const { frame: bestFace, quality: faceQuality } = await captureBestFaceFrame();
      if (!bestFace) {
        setStatus('IDENTITY_CHECK_FAILED');
        setIdentityVerification({
          verified: false,
          confidence: null,
          threshold: null,
          errorCode: 'FACE_CAPTURE_FAILED',
          errorMessage: 'Unable to capture a clear face frame. Ensure good lighting, remove obstructions, and position your face centered in the camera view.',
        });
        return false;
      }

      if (faceQuality && !faceQuality.ok) {
        const primaryIssue = faceQuality.issues?.[0];
        if (primaryIssue) {
          onWarning?.({
            event: 'WARNING',
            warningType: 'FACE_QUALITY_WARNING',
            message: primaryIssue.message,
            timestamp: new Date().toISOString(),
            details: { quality: faceQuality },
          });
        }
      }

      const registration = await registerFace(data.sessionId, bestFace);
      const confidence = Number(registration?.faceConfidence ?? registration?.confidence);
      const threshold = Number(registration?.confidenceThreshold ?? registration?.threshold);
      const aiVerified = Boolean(registration?.identityVerified);
      const confidenceOk = Number.isFinite(confidence) && Number.isFinite(threshold)
        ? confidence >= threshold
        : false;

      const verified = aiVerified || confidenceOk;

      const identityState = {
        verified,
        confidence: Number.isFinite(confidence) ? confidence : null,
        threshold: Number.isFinite(threshold) ? threshold : null,
        quality: faceQuality || null,
      };

      if (registration?.message && !verified) {
        identityState.errorMessage = registration.message;
        identityState.errorCode = registration.errorCode || 'IDENTITY_CHECK_FAILED';
      }

      setIdentityVerification(identityState);

      if (!verified) {
        setStatus('IDENTITY_CHECK_FAILED');
        return false;
      }
      return true;
    } catch (err) {
      console.error('Failed to start proctoring session:', err);
      const apiMessage = extractApiErrorMessage(err, START_SETUP_ERROR_MESSAGE);

      const errorCode = err?.response?.status ? `HTTP_${err.response.status}` : 'SETUP_START_FAILED';
      setIdentityVerification({
        verified: false,
        confidence: null,
        threshold: null,
        errorCode,
        errorMessage: apiMessage,
      });
      setStatus('IDENTITY_CHECK_FAILED');
      return false;
    }
  }, [
    assessmentId,
    studentId,
    initWebcam,
    initScreenShare,
    startScreenMonitor,
    captureBestFaceFrame,
    stopWebcam,
    safeMediaStatusUpdate,
    aiProctoringEnabled,
    buildDeviceContext,
  ]);

  const retryIdentityVerification = useCallback(async () => {
    if (!session?.sessionId) return false;
    setStatus('VERIFYING_IDENTITY');
    setIdentityVerification({
      verified: false,
      confidence: null,
      threshold: null,
    });

    try {
      await new Promise((r) => setTimeout(r, FACE_CAPTURE_STABILIZE_DELAY_MS));

      const { frame: bestFace, quality: faceQuality } = await captureBestFaceFrame();
      if (!bestFace) {
        setStatus('IDENTITY_CHECK_FAILED');
        setIdentityVerification({
          verified: false,
          confidence: null,
          threshold: null,
          errorCode: 'FACE_CAPTURE_FAILED',
          errorMessage: 'Unable to capture a clear face frame. Ensure good lighting, remove obstructions, and position your face centered in the camera view.',
        });
        return false;
      }

      if (faceQuality && !faceQuality.ok) {
        const primaryIssue = faceQuality.issues?.[0];
        if (primaryIssue) {
          onWarning?.({
            event: 'WARNING',
            warningType: 'FACE_QUALITY_WARNING',
            message: primaryIssue.message,
            timestamp: new Date().toISOString(),
            details: { quality: faceQuality },
          });
        }
      }

      const registration = await registerFace(session.sessionId, bestFace);
      const confidence = Number(registration?.faceConfidence ?? registration?.confidence);
      const threshold = Number(registration?.confidenceThreshold ?? registration?.threshold);
      const verified = Boolean(registration?.identityVerified)
        || (Number.isFinite(confidence) && Number.isFinite(threshold) && confidence >= threshold);

      setIdentityVerification({
        verified,
        confidence: Number.isFinite(confidence) ? confidence : null,
        threshold: Number.isFinite(threshold) ? threshold : null,
        quality: faceQuality || null,
        errorCode: verified ? null : (registration?.errorCode || 'IDENTITY_CHECK_FAILED'),
        errorMessage: verified ? null : (registration?.message || 'Identity verification failed. Please adjust lighting and ensure your face is clearly visible.'),
      });

      if (verified) {
        setStatus('PENDING_APPROVAL');
        return true;
      }
      setStatus('IDENTITY_CHECK_FAILED');
      return false;
    } catch (err) {
      const apiMessage = extractApiErrorMessage(err, 'Identity verification failed. Please retry.');
      setIdentityVerification({
        verified: false,
        confidence: null,
        threshold: null,
        errorCode: 'RETRY_FAILED',
        errorMessage: apiMessage,
      });
      setStatus('IDENTITY_CHECK_FAILED');
      return false;
    }
  }, [session, captureBestFaceFrame]);

  const startExamSession = useCallback(async () => {
    if (startExamInFlightRef.current) return false;
    startExamInFlightRef.current = true;

    try {
      const targetSessionId = existingSessionId || session?.sessionId;

      if (!targetSessionId) {
        return startSession();
      }

      if (aiProctoringEnabled) {
        const camOk = webcamReady || (await initWebcam());
        const screenOk = screenReady || (await initScreenShare());
        if (!camOk || !screenOk) {
          setStatus('MEDIA_SETUP_REQUIRED');
          return false;
        }
        startScreenMonitor();
      }

      if (sessionToken) {
        startAnalysisLoop(targetSessionId, sessionToken);
        return true;
      }

      const data = await startApprovedSession(targetSessionId);
      const merged = { sessionId: targetSessionId, ...data };
      setSession(merged);
      try { sessionStorage.setItem('proctoring_session', JSON.stringify(merged)); } catch {}
      setSessionToken(data.sessionToken);
      try { sessionStorage.setItem('proctoring_session_token', data.sessionToken); } catch {}
      setStatus(data.status || 'IN_PROGRESS');
      if (data.remainingMinutes) {
        setRemainingMinutes(data.remainingMinutes);
      }
      startAnalysisLoop(targetSessionId, data.sessionToken);
      return true;
    } catch (err) {
      const apiMessage = extractApiErrorMessage(err, START_EXAM_ERROR_MESSAGE);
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
    aiProctoringEnabled,
  ]);

  const endSession = useCallback(async () => {
    stopAnalysisLoop();
    releaseAllMediaStreams();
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
    try {
      sessionStorage.removeItem('proctoring_session');
      sessionStorage.removeItem('proctoring_session_token');
    } catch {}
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
      const saved = { sessionId: existingSessionId };
      const storedToken = typeof sessionStorage !== 'undefined' ? sessionStorage.getItem('proctoring_session_token') : null;
      if (storedToken && !sessionToken) {
        setSessionToken(storedToken);
      }
      setSession(saved);
      try { sessionStorage.setItem('proctoring_session', JSON.stringify(saved)); } catch {}

      try {
        const data = await getSessionStatus(existingSessionId);
        if (cancelled) return;

        if (!aiProctoringEnabled) {
          setStatus(data?.status || 'APPROVED');
          return;
        }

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
  }, [existingSessionId, enabled, webcamReady, screenReady, aiProctoringEnabled]);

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
        window.location.hostname === '127.0.0.1' ||
        window.location.hostname === '::1';

  const mediaSupport = useMemo(
    () => ({
      webcam: typeof navigator !== 'undefined' && !!navigator.mediaDevices?.getUserMedia,
      screen: typeof navigator !== 'undefined' && !!navigator.mediaDevices?.getDisplayMedia,
    }),
    []
  );

  const hasSession = !!(existingSessionId || session?.sessionId);
  const monitoringReady = aiProctoringEnabled
    ? webcamReady && screenReady && hasSession
    : hasSession;
  const streamHealth = aiProctoringEnabled
    ? (webcamReady && screenReady ? 'HEALTHY' : 'OFFLINE')
    : (hasSession ? 'HEALTHY' : 'OFFLINE');

  return {
    session,
    sessionToken,
    status,
    streamHealth,
    webcamReady,
    screenReady,
    monitoringReady,
    secureContext,
    mediaSupport,
    mediaErrors,
    identityVerification,
    remainingMinutes,
    startSession,
    startExamSession,
    endSession,
    retryIdentityVerification,
    videoRef,
    canvasRef,
  };
}
