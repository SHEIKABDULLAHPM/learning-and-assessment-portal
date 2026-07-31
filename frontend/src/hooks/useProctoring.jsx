import { useEffect, useRef, useCallback, useState, useMemo } from 'react';
import {
  startProctoringSession,
  registerFace,
  analyzeFrame,
  analyzeAudio,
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
  releaseAllMediaStreams,
  subscribeToMediaSession,
} from '../features/proctoring/mediaSessionManager';
import { isAiProctoringEnabled } from '../features/proctoring/proctoringPolicy';
import useWebSocket from './useWebSocket';

const CAPTURE_INTERVAL_MS = 800;
const HEARTBEAT_INTERVAL_MS = 10000;
const AUDIO_ANALYSIS_INTERVAL_MS = 2000;
const FACE_CAPTURE_STABILIZE_DELAY_MS = 800;
const FACE_CAPTURE_BEST_OF = 6;
const VIOLATION_COOLDOWN_MS = 10000;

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
  const initialShared = getMediaSessionSnapshot();
  const [session, setSession] = useState(null);
  const [status, setStatus] = useState('IDLE');
  const [sessionToken, setSessionToken] = useState(existingSessionToken || null);
  const [webcamReady, setWebcamReady] = useState(
    Boolean(initialShared?.webcam?.stream && initialShared.webcam.status === 'ready')
  );
  const [screenReady, setScreenReady] = useState(
    Boolean(initialShared?.screen?.stream && initialShared.screen.status === 'ready')
  );
  const [identityVerification, setIdentityVerification] = useState({
    verified: null,
    confidence: null,
    threshold: null,
    quality: null,
    errorCode: null,
    errorMessage: null,
  });
  const [mediaErrors, setMediaErrors] = useState({ webcam: null, screen: null });
  const [remainingMinutes, setRemainingMinutes] = useState(null);

  const videoRef = useRef(null);
  const captureVideoRef = useRef(null);
  const captureCanvasRef = useRef(null);
  const canvasRef = useRef(null);
  const streamRef = useRef(null);
  const screenStreamRef = useRef(null);
  const analysisIntervalRef = useRef(null);
  const heartbeatIntervalRef = useRef(null);
  const audioIntervalRef = useRef(null);
  const audioContextRef = useRef(null);
  const frameCounterRef = useRef(0);
  const analysisInFlightRef = useRef(false);
  const audioInFlightRef = useRef(false);
  const lastViolationAtRef = useRef({});
  const sessionIdRef = useRef(session?.sessionId);

  if (initialShared?.webcam?.stream) streamRef.current = initialShared.webcam.stream;
  if (initialShared?.screen?.stream) screenStreamRef.current = initialShared.screen.stream;

  useEffect(() => { sessionIdRef.current = session?.sessionId; }, [session]);

  const attachVideoRef = useCallback((node) => {
    videoRef.current = node;
    if (node) {
      const stream = streamRef.current || getMediaSessionSnapshot()?.webcam?.stream;
      if (stream) {
        node.srcObject = stream;
        node.play().catch(() => {});
      }
    }
  }, []);

  const ensureCaptureElements = useCallback(() => {
    if (!captureVideoRef.current) {
      const v = document.createElement('video');
      v.setAttribute('autoplay', '');
      v.setAttribute('playsinline', '');
      v.muted = true;
      v.style.position = 'fixed';
      v.style.top = '0';
      v.style.left = '0';
      v.style.width = '2px';
      v.style.height = '2px';
      v.style.opacity = '0';
      v.style.pointerEvents = 'none';
      document.body.appendChild(v);
      captureVideoRef.current = v;
      const stream = streamRef.current || getMediaSessionSnapshot()?.webcam?.stream;
      if (stream) {
        v.srcObject = stream;
        v.play().catch(() => {});
      }
    }
    if (!captureCanvasRef.current) {
      const c = document.createElement('canvas');
      c.style.display = 'none';
      document.body.appendChild(c);
      captureCanvasRef.current = c;
    }
    return { video: captureVideoRef.current, canvas: captureCanvasRef.current };
  }, []);

  useEffect(() => {
    const video = videoRef.current;
    const stream = streamRef.current;
    if (!video || !stream) return;
    video.srcObject = stream;
    video.play().catch(() => {});
  }, [webcamReady]);

  const effectivePolicy = useMemo(
    () => ({ aiProctoring: true, audioMonitoring: true, ...(policy || {}) }),
    [policy]
  );
  const aiProctoringEnabled = isAiProctoringEnabled(effectivePolicy);

  useEffect(() => {
    if (existingSessionToken && !sessionToken) {
      setSessionToken(existingSessionToken);
    }
  }, [existingSessionToken, sessionToken]);

  const emitViolation = useCallback((type, message, details) => {
    const now = Date.now();
    const last = lastViolationAtRef.current[type] || 0;
    if (now - last < VIOLATION_COOLDOWN_MS) return;
    lastViolationAtRef.current[type] = now;
    onViolation?.({
      event: 'VIOLATION',
      violationType: type,
      message,
      timestamp: new Date(now).toISOString(),
      ...details,
    });
  }, [onViolation]);

  const captureFrame = useCallback(() => {
    const video = captureVideoRef.current || videoRef.current;
    const canvas = captureCanvasRef.current || canvasRef.current;
    if (!video || !canvas || video.readyState < 2) return null;
    canvas.width = video.videoWidth;
    canvas.height = video.videoHeight;
    const ctx = canvas.getContext('2d');
    ctx.drawImage(video, 0, 0);
    return canvas.toDataURL('image/jpeg', 0.85).split(',')[1];
  }, []);

  const assessFrameQuality = useCallback(() => {
    const video = captureVideoRef.current || videoRef.current;
    const canvas = captureCanvasRef.current || canvasRef.current;
    if (!video || !canvas || video.readyState < 2) {
      return { ok: false, brightness: 0, issues: [{ code: 'FRAME_PROCESSING_ERROR', message: 'Camera not ready.' }] };
    }
    canvas.width = video.videoWidth;
    canvas.height = video.videoHeight;
    const ctx = canvas.getContext('2d');
    ctx.drawImage(video, 0, 0);
    const data = ctx.getImageData(0, 0, canvas.width, canvas.height).data;
    let totalBrightness = 0;
    let samples = 0;
    for (let i = 0; i < data.length; i += 8) {
      totalBrightness += (data[i] + data[i + 1] + data[i + 2]) / 3;
      samples++;
    }
    const avgBrightness = totalBrightness / Math.max(1, samples);
    const issues = [];
    if (avgBrightness < 15) issues.push({ code: 'POOR_LIGHTING', message: 'Lighting too dark.' });
    return { ok: avgBrightness >= 15, brightness: avgBrightness, issues };
  }, []);

  const captureBestFaceFrame = useCallback(async () => {
    let bestFrame = null;
    let bestScore = -1;
    for (let i = 0; i < FACE_CAPTURE_BEST_OF; i++) {
      const quality = assessFrameQuality();
      const frame = captureFrame();
      if (frame) {
        const score = quality.brightness;
        if (score > bestScore) {
          bestScore = score;
          bestFrame = frame;
        }
      }
      if (i < FACE_CAPTURE_BEST_OF - 1) {
        await new Promise((r) => setTimeout(r, 200));
      }
    }
    return bestFrame;
  }, [captureFrame, assessFrameQuality]);

  const stopAudioMonitor = useCallback(() => {
    if (audioIntervalRef.current) clearInterval(audioIntervalRef.current);
    audioIntervalRef.current = null;
    if (audioContextRef.current) {
      audioContextRef.current.close().catch(() => {});
      audioContextRef.current = null;
    }
  }, []);

  const startAudioMonitor = useCallback((sid, token) => {
    if (!streamRef.current || !token || !sid) return;
    const hasAudio = streamRef.current.getAudioTracks?.()?.length > 0;
    if (!hasAudio) return;
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return;
    stopAudioMonitor();
    try {
      const audioContext = new AudioCtx();
      const source = audioContext.createMediaStreamSource(streamRef.current);
      const analyser = audioContext.createAnalyser();
      analyser.fftSize = 2048;
      source.connect(analyser);
      audioContextRef.current = audioContext;
      const buffer = new Float32Array(analyser.fftSize);
      audioIntervalRef.current = setInterval(async () => {
        if (audioInFlightRef.current) return;
        analyser.getFloatTimeDomainData(buffer);
        const int16 = new Int16Array(buffer.length);
        for (let i = 0; i < buffer.length; i++) {
          const s = Math.max(-1, Math.min(1, buffer[i]));
          int16[i] = s < 0 ? s * 32768 : s * 32767;
        }
        const bytes = new Uint8Array(int16.buffer);
        const binary = String.fromCharCode(...bytes);
        const audioBase64 = btoa(binary);
        audioInFlightRef.current = true;
        try {
          const result = await analyzeAudio(sid, token, audioBase64, `audio-${Date.now()}`, Date.now());
          (result?.violations || []).forEach((v) => {
            emitViolation(
              v.violationType || v.violation || 'UNKNOWN_AUDIO_VIOLATION',
              v.details || 'Audio violation detected',
              { severity: v.severity, confidence: v.confidence }
            );
          });
        } catch { /* ignore */ }
        finally { audioInFlightRef.current = false; }
      }, AUDIO_ANALYSIS_INTERVAL_MS);
    } catch { /* best-effort */ }
  }, [emitViolation, stopAudioMonitor]);

  const initWebcam = useCallback(async () => {
    try {
      const shared = getMediaSessionSnapshot();
      if (shared?.webcam?.stream) {
      streamRef.current = shared.webcam.stream;
      const captureVideo = ensureCaptureElements().video;
      captureVideo.srcObject = shared.webcam.stream;
      captureVideo.play().catch(() => {});
      if (videoRef.current) {
        videoRef.current.srcObject = shared.webcam.stream;
        videoRef.current.play().catch(() => {});
      }
      setWebcamReady(true);
        return true;
      }
      const result = await ensureCameraPermission();
      if (!result.ok || !result.stream) {
        setMediaErrors((p) => ({ ...p, webcam: result.error || { message: 'Camera access denied.', code: 'WEBCAM_ERROR' } }));
        return false;
      }
      streamRef.current = result.stream;
      const captureVideo = ensureCaptureElements().video;
      captureVideo.srcObject = result.stream;
      captureVideo.play().catch(() => {});
      if (videoRef.current) {
        videoRef.current.srcObject = result.stream;
        videoRef.current.play().catch(() => {});
      }
      setWebcamReady(true);
      return true;
    } catch (err) {
      setMediaErrors((p) => ({ ...p, webcam: { message: err.message || 'Camera error.', code: 'WEBCAM_ERROR' } }));
      return false;
    }
  }, [ensureCaptureElements]);

  const initScreenShare = useCallback(async () => {
    try {
      const shared = getMediaSessionSnapshot();
      if (shared?.screen?.stream) {
        screenStreamRef.current = shared.screen.stream;
        setScreenReady(true);
        return true;
      }
      const result = await ensureScreenPermission();
      if (!result.ok || !result.stream) {
        setMediaErrors((p) => ({ ...p, screen: result.error || { message: 'Screen share denied.', code: 'SCREEN_ERROR' } }));
        return false;
      }
      const [track] = result.stream.getVideoTracks();
      if (track) {
        track.onended = () => {
          screenStreamRef.current = null;
          setScreenReady(false);
          emitViolation('screen-share-ended', 'Screen sharing stopped.');
        };
      }
      screenStreamRef.current = result.stream;
      setScreenReady(true);
      return true;
    } catch (err) {
      setMediaErrors((p) => ({ ...p, screen: { message: err.message || 'Screen share error.', code: 'SCREEN_ERROR' } }));
      return false;
    }
  }, [emitViolation]);

  const startHeartbeat = useCallback((sid, token) => {
    if (heartbeatIntervalRef.current) clearInterval(heartbeatIntervalRef.current);
    let failCount = 0;
    heartbeatIntervalRef.current = setInterval(async () => {
      try {
        await heartbeat(sid, token, { clientTimestamp: Date.now(), deviceState: 'ACTIVE' });
        failCount = 0;
      } catch {
        failCount++;
        if (failCount >= 3) {
          onWarning?.({ event: 'WARNING', warningType: 'NETWORK_UNSTABLE', message: 'Network unstable.', timestamp: new Date().toISOString() });
        }
      }
    }, HEARTBEAT_INTERVAL_MS);
  }, [onWarning]);

  const startAnalysisLoop = useCallback((sid, token) => {
    if (analysisIntervalRef.current) clearInterval(analysisIntervalRef.current);
    startHeartbeat(sid, token);
    analysisIntervalRef.current = setInterval(async () => {
      if (analysisInFlightRef.current || !aiProctoringEnabled) return;
      const frame = captureFrame();
      if (!frame) return;
      frameCounterRef.current += 1;
      analysisInFlightRef.current = true;
      try {
        const result = await analyzeFrame(sid, token, frame, `frame-${frameCounterRef.current}`, Date.now());
        (result?.violations || []).forEach((v) => {
          emitViolation(
            v.violationType || v.violation || 'UNKNOWN_VIOLATION',
            v.details || 'Violation detected',
            { severity: v.severity, confidence: v.confidence }
          );
        });
      } catch { /* ignore */ }
      finally { analysisInFlightRef.current = false; }
    }, CAPTURE_INTERVAL_MS);
    if (aiProctoringEnabled) startAudioMonitor(sid, token);
  }, [captureFrame, emitViolation, startAudioMonitor, startHeartbeat]);

  const stopAnalysisLoop = useCallback(() => {
    if (analysisIntervalRef.current) clearInterval(analysisIntervalRef.current);
    if (heartbeatIntervalRef.current) clearInterval(heartbeatIntervalRef.current);
    stopAudioMonitor();
    analysisIntervalRef.current = null;
    heartbeatIntervalRef.current = null;
  }, [stopAudioMonitor]);

  const buildDeviceContext = useCallback(() => {
    if (typeof window === 'undefined') return {};
    const raw = [
      navigator.userAgent || '',
      navigator.platform || '',
      `${window.screen?.width || 0}x${window.screen?.height || 0}`,
      Intl.DateTimeFormat?.().resolvedOptions?.().timeZone || '',
    ].join('|');
    let hash = 0;
    for (let i = 0; i < raw.length; i++) hash = ((hash << 5) - hash + raw.charCodeAt(i)) | 0;
    return { deviceHash: `dv-${Math.abs(hash)}`, userAgent: navigator.userAgent, platform: navigator.platform, screenResolution: `${screen.width}x${screen.height}`, timezone: Intl.DateTimeFormat?.().resolvedOptions?.().timeZone };
  }, []);

  const handleWsMessage = useCallback((data) => {
    const event = String(data?.event || data?.eventType || '').toUpperCase();
    if (event === 'WARNING') onWarning?.(data);
    else if (event === 'VIOLATION' || event === 'VIOLATION_DETECTED') onViolation?.(data);
    else if (data.status) { setStatus(data.status); onStatusChange?.(data); }
  }, [onViolation, onWarning, onStatusChange]);

  const sessionId = session?.sessionId;

  useWebSocket({
    enabled: !!sessionId,
    subscriptions: sessionId
      ? [{ destination: `/topic/proctoring/session/${sessionId}/status`, callback: handleWsMessage }]
      : [],
  });

  const startSession = useCallback(async () => {
    if (!assessmentId) return false;
    setStatus('STARTING');
    setIdentityVerification({ verified: null, confidence: null, threshold: null, quality: null, errorCode: null, errorMessage: null });
    try {
      console.debug('[LAP:startSession] begin, aiProctoringEnabled=', aiProctoringEnabled);
      if (aiProctoringEnabled) {
        if (!await initWebcam()) { setStatus('WEBCAM_DENIED'); console.debug('[LAP:startSession] WEBCAM_DENIED'); return false; }
        console.debug('[LAP:startSession] webcam ok, stream=', !!streamRef.current);
        if (!await initScreenShare()) { releaseAllMediaStreams(); setStatus('MEDIA_SETUP_REQUIRED'); console.debug('[LAP:startSession] SCREEN_DENIED'); return false; }
        console.debug('[LAP:startSession] screen ok, screenStream=', !!screenStreamRef.current);
      }

      console.debug('[LAP:startSession] calling startProctoringSession...');
      const data = await startProctoringSession(assessmentId, {
        studentId,
        webcamReady: !!streamRef.current,
        screenReady: !!screenStreamRef.current,
        ...buildDeviceContext(),
      });
      console.debug('[LAP:startSession] session response=', data);
      setSession(data);
      setStatus(data.status || 'PENDING_APPROVAL');

      if (!aiProctoringEnabled) return true;

      setStatus('VERIFYING_IDENTITY');
      console.debug('[LAP:startSession] VERIFYING_IDENTITY, waiting stabilize');
      await new Promise((r) => setTimeout(r, FACE_CAPTURE_STABILIZE_DELAY_MS));
      console.debug('[LAP:startSession] capturing best face, videoReady=', (captureVideoRef.current || videoRef.current)?.readyState);
      const bestFace = await captureBestFaceFrame();
      console.debug('[LAP:startSession] bestFace len=', bestFace ? bestFace.length : null);
      if (!bestFace) {
        setStatus('IDENTITY_CHECK_FAILED');
        console.debug('[LAP:startSession] IDENTITY_CHECK_FAILED (no frame)');
        return false;
      }
      console.debug('[LAP:startSession] calling registerFace...');
      const registration = await Promise.race([
        registerFace(data.sessionId, bestFace),
        new Promise((_, reject) =>
          setTimeout(
            () => reject(new Error('Identity verification timed out. Please retry.')),
            25000,
          ),
        ),
      ]);
      console.debug('[LAP:startSession] registerFace result=', registration);
      const confidence = Number(registration?.faceConfidence ?? registration?.confidence ?? 0);
      const threshold = Number(registration?.confidenceThreshold ?? registration?.threshold ?? 0.55);
      const errorCode = registration?.errorCode ?? null;
      const errorMessage = registration?.message ?? null;
      const verified = Boolean(registration?.identityVerified) || (confidence >= threshold && confidence > 0);
      setIdentityVerification({ verified, confidence, threshold, quality: null, errorCode, errorMessage });
      if (!verified) { setStatus('IDENTITY_CHECK_FAILED'); console.debug('[LAP:startSession] IDENTITY_CHECK_FAILED (not verified)'); return false; }
      setStatus(data.status || 'PENDING_APPROVAL');
      console.debug('[LAP:startSession] DONE, verified=true');
      return true;
    } catch (err) {
      console.debug('[LAP:startSession] CATCH error=', err?.message, err?.response?.data);
      setStatus('IDENTITY_CHECK_FAILED');
      return false;
    }
  }, [assessmentId, studentId, aiProctoringEnabled, initWebcam, initScreenShare, captureBestFaceFrame, buildDeviceContext]);

  const startExamSession = useCallback(async () => {
    const targetId = existingSessionId || session?.sessionId;
    console.debug('[LAP:startExamSession] targetId=', targetId, 'existingSessionId=', existingSessionId, 'sessionToken=', sessionToken);
    if (!targetId) return startSession();
    if (aiProctoringEnabled && !webcamReady) await initWebcam();
    if (aiProctoringEnabled && !screenReady) await initScreenShare();

    if (!sessionToken) {
      const data = await startApprovedSession(targetId);
      setSession((prev) => ({ ...prev, ...data }));
      setSessionToken(data.sessionToken);
      setStatus(data.status || 'IN_PROGRESS');
      if (data.remainingMinutes) setRemainingMinutes(data.remainingMinutes);
      startAnalysisLoop(targetId, data.sessionToken);
    } else {
      startAnalysisLoop(targetId, sessionToken);
    }
    return true;
  }, [existingSessionId, session, sessionToken, startSession, aiProctoringEnabled, webcamReady, screenReady, initWebcam, initScreenShare, startAnalysisLoop]);

  const endSession = useCallback(async () => {
    stopAnalysisLoop();
    releaseAllMediaStreams();
    if (session?.sessionId) {
      try { await endProctoringSession(session.sessionId); } catch { /* ignore */ }
    }
    setStatus('ENDED');
    setSession(null);
    setSessionToken(null);
    setIdentityVerification({ verified: null, confidence: null, threshold: null, quality: null, errorCode: null, errorMessage: null });
  }, [session, stopAnalysisLoop]);

  useEffect(() => {
    if (status !== 'PENDING_APPROVAL' || !sessionId) return;
    const poll = setInterval(async () => {
      try {
        const data = await getSessionStatus(sessionId);
        if (data.status !== 'PENDING_APPROVAL') {
          setStatus(data.status);
          onStatusChange?.(data);
        }
      } catch { /* ignore */ }
    }, 5000);
    return () => clearInterval(poll);
  }, [status, sessionId, onStatusChange]);

  useEffect(() => {
    if (!existingSessionId || !enabled) return;
    let cancelled = false;
    (async () => {
      try {
        const data = await getSessionStatus(existingSessionId);
        if (!cancelled) setStatus(data?.status || 'APPROVED');
      } catch { if (!cancelled) setStatus('MEDIA_SETUP_REQUIRED'); }
    })();
    return () => { cancelled = true; };
  }, [existingSessionId, enabled]);

  useEffect(() => {
    return () => { stopAnalysisLoop(); };
  }, [stopAnalysisLoop]);

  const retryIdentityVerification = useCallback(async () => {
    setIdentityVerification({ verified: null, confidence: null, threshold: null, quality: null, errorCode: null, errorMessage: null });
    await startSession();
  }, [startSession]);

  const secureContext = typeof window === 'undefined' || window.isSecureContext ||
    ['localhost', '127.0.0.1', '::1'].includes(window.location?.hostname);

  return {
    session, sessionToken, status, streamHealth: aiProctoringEnabled
      ? (webcamReady && screenReady && !!session?.sessionId ? 'HEALTHY' : 'OFFLINE')
      : (!!session?.sessionId ? 'HEALTHY' : 'OFFLINE'),
    webcamReady, screenReady, secureContext,
    monitoringReady: aiProctoringEnabled ? webcamReady && screenReady && !!session?.sessionId : !!session?.sessionId,
    mediaSupport: useMemo(() => ({
      webcam: typeof navigator !== 'undefined' && !!navigator.mediaDevices?.getUserMedia,
      screen: typeof navigator !== 'undefined' && !!navigator.mediaDevices?.getDisplayMedia,
    }), []),
    mediaErrors, identityVerification, retryIdentityVerification,
    remainingMinutes, startSession, startExamSession, endSession, videoRef, canvasRef,
    attachVideoRef,
  };
}
