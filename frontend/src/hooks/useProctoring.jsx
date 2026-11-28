import { useEffect, useRef, useCallback, useState, useMemo } from 'react';
import {
  startProctoringSession,
  registerFace,
  analyzeFrame,
  analyzeAudio,
  startProctoringExam,
  endProctoringSession,
  getSessionStatus,
  heartbeat,
  updateMediaStatus,
  getMyActiveSession,
} from '../features/proctoring/proctoringService';
import {
  ensureScreenPermission,
  getMediaSessionSnapshot,
  releaseAllMediaStreams,
  requestWebcam,
} from '../features/proctoring/mediaSessionManager';
import { getProfile } from '../features/user/userService';
import { assetUrl } from '../lib/assets';
import { isAiProctoringEnabled } from '../features/proctoring/proctoringPolicy';
import useWebSocket from './useWebSocket';

// Bandwidth/CPU budget: 500 concurrent students each pushing webcam + screen +
// audio frames is the dominant load on the backend and AI engine. Intervals are
// sized so a single student stays well under the rate limits while still giving
// the engine continuous frames. The in-flight guard already prevents interval
// pile-up when the backend is slow.
const CAPTURE_INTERVAL_MS = 2000;
const HEARTBEAT_INTERVAL_MS = 10000;
const AUDIO_ANALYSIS_INTERVAL_MS = 5000;
const FACE_CAPTURE_STABILIZE_DELAY_MS = 800;
const FACE_CAPTURE_BEST_OF = 5;
const FACE_CAPTURE_SAMPLE_INTERVAL_MS = 220;
const VIOLATION_COOLDOWN_MS = 10000;
const SCREEN_STREAM_INTERVAL_MS = 5000;
const WEBCAM_RECONNECT_ATTEMPTS = 3;
const WEBCAM_RECONNECT_DELAY_MS = 2000;
const WEBCAM_WATCHDOG_INTERVAL_MS = 3000;
// Webcam frames are downscaled to at most this width before being base64'd —
// face detection/verification works at ~640px (the engine upsizes small faces),
// and a 640px JPEG is ~4x smaller than a 1280px one.
const WEBCAM_FRAME_MAX_WIDTH = 640;
const WEBCAM_FRAME_QUALITY = 0.7;

// Tracks we've already wired lifecycle handlers onto, so re-initialization never
// stacks duplicate handlers on the same MediaStreamTrack.
const boundWebcamTracks = typeof WeakSet !== 'undefined' ? new WeakSet() : null;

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
  // The real reason setup failed (e.g. outside the booked slot window). The
  // UI shows this instead of mislabeling every start failure as an identity
  // verification problem.
  const [setupError, setSetupError] = useState(null);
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
    profileSimilarity: null,
  });
  const [mediaErrors, setMediaErrors] = useState({ webcam: null, screen: null });
  const [remainingMinutes, setRemainingMinutes] = useState(null);
  // Absolute server deadline (epoch ms). The exam countdown must tick from this
  // anchor instead of re-deriving from minute-truncated `remainingMinutes`, or
  // every status poll would silently rewind the clock by up to 59 seconds.
  const [examDeadlineAt, setExamDeadlineAt] = useState(null);
  const [capturing, setCapturing] = useState(false);
  const [profilePhotoUrl, setProfilePhotoUrl] = useState(null);
  // Continuous identity verification status from the AI engine's per-frame
  // analysis (live webcam matched against the profile photo / registration).
  const [identityLive, setIdentityLive] = useState({
    verified: null,
    confidence: null,
    lastCheckAt: null,
  });

  const videoRef = useRef(null);
  const captureVideoRef = useRef(null);
  const captureCanvasRef = useRef(null);
  const canvasRef = useRef(null);
  const streamRef = useRef(null);
  const screenStreamRef = useRef(null);
  const screenTrackRef = useRef(null);
  const screenCaptureVideoRef = useRef(null);
  const screenCaptureCanvasRef = useRef(null);
  const analysisIntervalRef = useRef(null);
  const analysisTimeoutRef = useRef(null);
  const currentIntervalMsRef = useRef(CAPTURE_INTERVAL_MS);
  const heartbeatIntervalRef = useRef(null);
  const audioIntervalRef = useRef(null);
  const screenStreamingRef = useRef(null);
  const audioContextRef = useRef(null);
  const frameCounterRef = useRef(0);
  const analysisInFlightRef = useRef(false);
  const audioInFlightRef = useRef(false);
  const lastViolationAtRef = useRef({});
  const sessionIdRef = useRef(session?.sessionId);
  const sessionTokenRef = useRef(existingSessionToken || null);
  const webcamTrackRef = useRef(null);
  const webcamReadyRef = useRef(
    Boolean(initialShared?.webcam?.stream && initialShared.webcam.status === 'ready')
  );
  const webcamWatchdogRef = useRef(null);
  const webcamRetryCountRef = useRef(0);
  const webcamDownRef = useRef(false);
  const initWebcamRef = useRef(null);

  if (initialShared?.webcam?.stream) streamRef.current = initialShared.webcam.stream;
  if (initialShared?.screen?.stream) screenStreamRef.current = initialShared.screen.stream;

  useEffect(() => { sessionIdRef.current = session?.sessionId; }, [session]);
  useEffect(() => { sessionTokenRef.current = sessionToken; }, [sessionToken]);
  useEffect(() => { webcamReadyRef.current = webcamReady; }, [webcamReady]);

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

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const profile = await getProfile();
        if (!cancelled && profile?.avatarUrl) setProfilePhotoUrl(assetUrl(profile.avatarUrl));
      } catch { /* profile photo is optional */ }
    })();
    return () => { cancelled = true; };
  }, []);

  const ensureScreenCaptureElements = useCallback(() => {
    if (!screenCaptureVideoRef.current) {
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
      screenCaptureVideoRef.current = v;
    }
    if (!screenCaptureCanvasRef.current) {
      const c = document.createElement('canvas');
      c.style.display = 'none';
      document.body.appendChild(c);
      screenCaptureCanvasRef.current = c;
    }
    const v = screenCaptureVideoRef.current;
    const stream = screenStreamRef.current;
    if (stream && v.srcObject !== stream) {
      v.srcObject = stream;
      v.play().catch(() => {});
    }
    return { video: screenCaptureVideoRef.current, canvas: screenCaptureCanvasRef.current };
  }, []);

  const effectivePolicy = useMemo(
    () => ({ aiProctoring: true, audioMonitoring: true, ...(policy || {}) }),
    [policy]
  );
  const aiProctoringEnabled = isAiProctoringEnabled(effectivePolicy);
  const webcamMonitoringEnabled = policy?.webcamMonitoring !== false;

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
    const video = videoRef.current;
    const canvas = canvasRef.current || captureCanvasRef.current;
    if (!video || !canvas || video.readyState < 2) return null;
    const track = webcamTrackRef.current;
    if (track && (track.readyState === 'ended' || track.muted)) return null;
    const srcW = video.videoWidth;
    const srcH = video.videoHeight;
    if (!srcW || !srcH) return null;
    const scale = Math.min(1, WEBCAM_FRAME_MAX_WIDTH / srcW);
    canvas.width = Math.max(1, Math.round(srcW * scale));
    canvas.height = Math.max(1, Math.round(srcH * scale));
    const ctx = canvas.getContext('2d');
    ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
    return canvas.toDataURL('image/jpeg', WEBCAM_FRAME_QUALITY).split(',')[1];
  }, []);

  // Samples several frames and returns the sharpest, best-exposed one. Unlike a
  // single capture, this tolerates brief motion blur / auto-exposure settling so
  // the AI identity engine gets a usable face — reducing false "no face detected".
  const captureBestFaceFrame = useCallback(async () => {
    const video = videoRef.current;
    const canvas = canvasRef.current || captureCanvasRef.current;
    if (!video || !canvas || video.readyState < 2) return null;
    const track = webcamTrackRef.current;
    if (track && (track.readyState === 'ended' || track.muted)) return null;

    const w = video.videoWidth;
    const h = video.videoHeight;
    if (!w || !h) return null;
    canvas.width = w;
    canvas.height = h;
    const ctx = canvas.getContext('2d');

    const scoreFrame = () => {
      ctx.drawImage(video, 0, 0);
      let data;
      try {
        data = ctx.getImageData(0, 0, w, h).data;
      } catch {
        return { score: 0, dataUrl: null };
      }
      const x0 = Math.floor(w * 0.3);
      const x1 = Math.floor(w * 0.7);
      const y0 = Math.floor(h * 0.2);
      const y1 = Math.floor(h * 0.8);
      let sum = 0;
      let sumSq = 0;
      let n = 0;
      for (let y = y0; y < y1; y += 4) {
        for (let x = x0; x < x1; x += 4) {
          const idx = (y * w + x) * 4;
          const lum = 0.299 * data[idx] + 0.587 * data[idx + 1] + 0.114 * data[idx + 2];
          sum += lum;
          sumSq += lum * lum;
          n++;
        }
      }
      if (!n) return { score: 0, dataUrl: null };
      const mean = sum / n;
      const variance = Math.max(0, sumSq / n - mean * mean);
      // Prefer sharp (high center variance) AND reasonably lit frames; never a
      // hard gate — just picks the best sample.
      return { score: variance + mean * 0.15, dataUrl: canvas.toDataURL('image/jpeg', 0.85).split(',')[1] };
    };

    let best = null;
    for (let i = 0; i < FACE_CAPTURE_BEST_OF; i++) {
      if (track && (track.readyState === 'ended' || track.muted)) return best ? best.dataUrl : null;
      const sample = scoreFrame();
      if (sample.dataUrl && (!best || sample.score > best.score)) best = sample;
      await new Promise((resolve) => setTimeout(resolve, FACE_CAPTURE_SAMPLE_INTERVAL_MS));
    }
    return best ? best.dataUrl : null;
  }, []);

  const captureScreenFrame = useCallback(() => {
    let video = screenCaptureVideoRef.current;
    let canvas = screenCaptureCanvasRef.current;
    if (!video || !canvas) {
      const els = ensureScreenCaptureElements();
      video = els.video;
      canvas = els.canvas;
    }
    if (!video || !canvas || video.readyState < 2) return null;

    const maxW = 1280;
    const scale = Math.min(1, maxW / (video.videoWidth || 1));
    canvas.width = Math.max(1, Math.round((video.videoWidth || 0) * scale));
    canvas.height = Math.max(1, Math.round((video.videoHeight || 0) * scale));
    const ctx = canvas.getContext('2d');
    ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
    return canvas.toDataURL('image/jpeg', 0.8).split(',')[1];
  }, [ensureScreenCaptureElements]);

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
      // The engine's speech-spectrum logic (voice band, entropy) is calibrated
      // per sample rate. Browsers capture at the hardware rate (usually 44.1/48
      // kHz), so the true rate must travel with the PCM chunk — analyzing it as
      // a fixed 16 kHz stream would misplace every frequency bin.
      const sampleRate = audioContext.sampleRate || 16000;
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
        let binary = '';
        for (let i = 0; i < bytes.length; i++) {
          binary += String.fromCharCode(bytes[i]);
        }
        const audioBase64 = btoa(binary);
        audioInFlightRef.current = true;
        try {
          const result = await analyzeAudio(
            sid,
            token,
            audioBase64,
            `audio-${Date.now()}`,
            Date.now(),
            sampleRate,
          );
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

  const reportWebcamState = useCallback(async (ready, reason) => {
    const sid = sessionIdRef.current;
    const token = sessionTokenRef.current;
    if (!sid || !token) return;
    try {
      await updateMediaStatus(
        sid,
        { webcamReady: ready, ...(reason ? { reason } : {}) },
        token
      );
    } catch { /* best-effort webcam state report */ }
  }, []);

  const handleWebcamTrackDown = useCallback((why) => {
    if (webcamDownRef.current) return;
    webcamDownRef.current = true;
    webcamTrackRef.current = null;
    streamRef.current = null;
    setWebcamReady(false);
    setMediaErrors((p) => ({
      ...p,
      webcam: { message: 'Camera disconnected. Keep your face visible.', code: 'WEBCAM_DISCONNECTED' },
    }));
    emitViolation(
      'camera-disconnected',
      why === 'mute'
        ? 'Camera interrupted by the system. Keep your face visible.'
        : 'Camera disconnected. Keep your face visible.'
    );
    reportWebcamState(false, 'CAMERA_DISCONNECTED');
    webcamRetryCountRef.current += 1;
    if (webcamRetryCountRef.current <= WEBCAM_RECONNECT_ATTEMPTS) {
      setTimeout(async () => {
        // initWebcam is declared below this callback (they reference each other),
        // so it must NOT appear in the deps array — reading it here would hit the
        // temporal dead zone during render. The ref is assigned every render.
        const init = initWebcamRef.current;
        const ok = init ? await init() : false;
        if (ok) {
          webcamDownRef.current = false;
          webcamRetryCountRef.current = 0;
          setMediaErrors((p) => ({ ...p, webcam: null }));
          reportWebcamState(true, 'CAMERA_RECONNECTED');
        }
      }, WEBCAM_RECONNECT_DELAY_MS);
    }
  }, [emitViolation, reportWebcamState]);

  const attachWebcamTrackHandlers = useCallback((stream) => {
    if (!stream) return;
    const [track] = stream.getVideoTracks();
    webcamTrackRef.current = track || null;
    if (track && boundWebcamTracks) {
      if (boundWebcamTracks.has(track)) return;
      boundWebcamTracks.add(track);
      // addEventListener so these coexist with mediaSessionManager's own lifecycle
      // tracking instead of clobbering it (single-slot onended/onmute vs listeners).
      track.addEventListener('ended', () => handleWebcamTrackDown('ended'));
      track.addEventListener('mute', () => handleWebcamTrackDown('mute'));
track.addEventListener('unmute', () => {
        setWebcamReady(true);
        reportWebcamState(true, 'CAMERA_RECONNECTED');
      });
    }
  }, [handleWebcamTrackDown, reportWebcamState]);

  const initWebcam = useCallback(async () => {
    try {
      const shared = getMediaSessionSnapshot();
      const sharedTrack = shared?.webcam?.stream?.getVideoTracks?.()?.find(
        (t) => t.readyState === 'live' && !t.muted
      );
      if (shared?.webcam?.stream && sharedTrack) {
      streamRef.current = shared.webcam.stream;
      attachWebcamTrackHandlers(shared.webcam.stream);
      const captureVideo = ensureCaptureElements().video;
      captureVideo.srcObject = shared.webcam.stream;
      captureVideo.play().catch(() => {});
      if (videoRef.current) {
        videoRef.current.srcObject = shared.webcam.stream;
        videoRef.current.play().catch(() => {});
      }
      setWebcamReady(true);
      webcamDownRef.current = false;
      webcamRetryCountRef.current = 0;
        return true;
      }
      const result = await requestWebcam({ withAudio: !!effectivePolicy.audioMonitoring });
      if (!result.ok || !result.stream) {
        setMediaErrors((p) => ({ ...p, webcam: result.error || { message: 'Camera access denied.', code: 'WEBCAM_ERROR' } }));
        return false;
      }
      streamRef.current = result.stream;
      attachWebcamTrackHandlers(result.stream);
      const captureVideo = ensureCaptureElements().video;
      captureVideo.srcObject = result.stream;
      captureVideo.play().catch(() => {});
      if (videoRef.current) {
        videoRef.current.srcObject = result.stream;
        videoRef.current.play().catch(() => {});
      }
      setWebcamReady(true);
      webcamDownRef.current = false;
      webcamRetryCountRef.current = 0;
      return true;
    } catch (err) {
      setMediaErrors((p) => ({ ...p, webcam: { message: err.message || 'Camera error.', code: 'WEBCAM_ERROR' } }));
      return false;
    }
  }, [ensureCaptureElements, attachWebcamTrackHandlers, effectivePolicy.audioMonitoring]);

  initWebcamRef.current = initWebcam;

  const handleScreenTrackEnded = useCallback(() => {
    screenStreamRef.current = null;
    screenTrackRef.current = null;
    setScreenReady(false);
    emitViolation('screen-share-ended', 'Screen sharing stopped.');
    const sid = sessionIdRef.current;
    const token = sessionTokenRef.current;
    if (sid && token) {
      updateMediaStatus(sid, { screenReady: false, reason: 'SCREEN_SHARE_ENDED' }, token).catch(() => {});
    }
  }, [emitViolation]);

  const initScreenShare = useCallback(async () => {
    try {
      const shared = getMediaSessionSnapshot();
      if (shared?.screen?.stream) {
        screenStreamRef.current = shared.screen.stream;
        const captureScreenVideo = ensureScreenCaptureElements().video;
        if (captureScreenVideo.srcObject !== shared.screen.stream) {
          captureScreenVideo.srcObject = shared.screen.stream;
          captureScreenVideo.play().catch(() => {});
        }
        const [track] = shared.screen.stream.getVideoTracks();
        screenTrackRef.current = track || null;
        if (track) {
          track.onended = handleScreenTrackEnded;
        }
        setScreenReady(true);
        return true;
      }
      const result = await ensureScreenPermission();
      if (!result.ok || !result.stream) {
        setMediaErrors((p) => ({ ...p, screen: result.error || { message: 'Screen share denied.', code: 'SCREEN_ERROR' } }));
        return false;
      }
      const [track] = result.stream.getVideoTracks();
      screenTrackRef.current = track || null;
      if (track) {
        track.onended = handleScreenTrackEnded;
      }
      screenStreamRef.current = result.stream;
      const captureScreenVideo = ensureScreenCaptureElements().video;
      captureScreenVideo.srcObject = result.stream;
      captureScreenVideo.play().catch(() => {});
      setScreenReady(true);
      return true;
    } catch (err) {
      setMediaErrors((p) => ({ ...p, screen: { message: err.message || 'Screen share error.', code: 'SCREEN_ERROR' } }));
      return false;
    }
  }, [ensureScreenCaptureElements, handleScreenTrackEnded]);

  const startHeartbeat = useCallback((sid, token) => {
    if (heartbeatIntervalRef.current) clearInterval(heartbeatIntervalRef.current);
    let failCount = 0;
    heartbeatIntervalRef.current = setInterval(async () => {
      try {
        const result = await heartbeat(sid, token, { clientTimestamp: Date.now(), deviceState: 'ACTIVE' });
        failCount = 0;
        // The backend reports a terminal status (inactivity/device termination, etc.)
        // over the HTTP heartbeat when the WebSocket is unreachable. Surface it so the
        // student's client tears down instead of showing a stale live exam.
        const status = result?.status;
        if (status && (status === 'TERMINATED' || status === 'INVALIDATED' || status === 'COMPLETED' || status === 'REJECTED')) {
          onStatusChange?.({ status, rejectionReason: result?.rejectionReason || result?.reason || '' });
          if (heartbeatIntervalRef.current) {
            clearInterval(heartbeatIntervalRef.current);
            heartbeatIntervalRef.current = null;
          }
        }
      } catch (err) {
        // Distinguish auth/server errors from real network failures.
        // A 401/403 means the session token is invalid or the session was
        // terminated — surface the terminal status instead of "Network Unstable".
        // A 400 means the session is no longer active (rejected, invalidated,
        // completed, etc.) — also surface as terminal rather than "Network Unstable".
        const status = err?.response?.status;
        if (status === 401 || status === 403 || status === 400) {
          // Try to extract the actual rejection reason from the response body
          const body = err?.response?.data;
          const reason = body?.rejectionReason || body?.reason || body?.message || 'Session ended by instructor';
          onStatusChange?.({
            status: 'TERMINATED',
            rejectionReason: reason,
          });
          if (heartbeatIntervalRef.current) {
            clearInterval(heartbeatIntervalRef.current);
            heartbeatIntervalRef.current = null;
          }
          return;
        }
        failCount++;
        // STU-026b: warn once the failure streak is confirmed (3 missed 10s
        // heartbeats), then at most once every ~5 min (30 ticks) while the
        // outage lasts — the old `failCount >= 3` re-fired every tick and
        // flooded the banner/toast for the whole disconnect.
        if (failCount === 3 || failCount % 30 === 0) {
          onWarning?.({ event: 'WARNING', warningType: 'NETWORK_UNSTABLE', message: 'Network unstable.', timestamp: new Date().toISOString() });
        }
      }
    }, HEARTBEAT_INTERVAL_MS);
  }, [onWarning, onStatusChange]);

  const startWebcamWatchdog = useCallback(() => {
    if (webcamWatchdogRef.current) clearInterval(webcamWatchdogRef.current);
    webcamWatchdogRef.current = setInterval(() => {
      const track = webcamTrackRef.current;
      if (webcamReadyRef.current && track && (track.readyState === 'ended' || track.muted)) {
        handleWebcamTrackDown('watchdog');
      }
    }, WEBCAM_WATCHDOG_INTERVAL_MS);
  }, [handleWebcamTrackDown]);

  const scheduleAnalysisTick = useCallback((sid, token, delayMs) => {
    if (analysisTimeoutRef.current) clearTimeout(analysisTimeoutRef.current);
    analysisTimeoutRef.current = setTimeout(async () => {
      if (!analysisIntervalRef.current) return;
      if (analysisInFlightRef.current || (!aiProctoringEnabled && !webcamMonitoringEnabled)) {
        scheduleAnalysisTick(sid, token, currentIntervalMsRef.current);
        return;
      }
      const frame = captureFrame();
      if (!frame) {
        scheduleAnalysisTick(sid, token, currentIntervalMsRef.current);
        return;
      }
      frameCounterRef.current += 1;
      analysisInFlightRef.current = true;
      try {
        const result = await analyzeFrame(sid, token, frame, `frame-${frameCounterRef.current}`, Date.now());
        if (result?.nextIntervalMs && typeof result.nextIntervalMs === 'number' && result.nextIntervalMs >= 1000) {
          currentIntervalMsRef.current = result.nextIntervalMs;
        }
        if (typeof result?.identityVerified === 'boolean' || typeof result?.identityMatch === 'boolean') {
          const verified = result.identityVerified === true || result.identityMatch === true;
          setIdentityLive({
            verified,
            confidence: result.identityConfidence != null ? Number(result.identityConfidence) : null,
            lastCheckAt: Date.now(),
          });
        }
        (result?.violations || []).forEach((v) => {
          emitViolation(
            v.violationType || v.violation || 'UNKNOWN_VIOLATION',
            v.details || 'Violation detected',
            { severity: v.severity, confidence: v.confidence }
          );
        });
      } catch { /* ignore */ }
      finally {
        analysisInFlightRef.current = false;
        scheduleAnalysisTick(sid, token, currentIntervalMsRef.current);
      }
    }, delayMs);
  }, [aiProctoringEnabled, webcamMonitoringEnabled, captureFrame, emitViolation]);

  const startAnalysisLoop = useCallback((sid, token) => {
    if (analysisIntervalRef.current) clearInterval(analysisIntervalRef.current);
    if (analysisTimeoutRef.current) clearTimeout(analysisTimeoutRef.current);
    startHeartbeat(sid, token);
    startWebcamWatchdog();
    analysisIntervalRef.current = true;
    scheduleAnalysisTick(sid, token, currentIntervalMsRef.current);

    if (screenStreamingRef.current) clearInterval(screenStreamingRef.current);
    screenStreamingRef.current = setInterval(async () => {
      // Only stream a screen frame while the screen-share stream is genuinely
      // live. A dead/missing track must never re-assert screenReady:true with a
      // stale frozen frame — that would make the monitor show a disconnected
      // screen feed as live. This also doubles as a watchdog for silent track
      // ends (tracks that stop without firing onended).
      const track = screenTrackRef.current;
      if (track && track.readyState === 'ended') {
        if (screenStreamRef.current) handleScreenTrackEnded();
        return;
      }
      if (!screenStreamRef.current) return;
      const frame = captureScreenFrame();
      if (!frame) return;
      try {
        await updateMediaStatus(sid, { screenFrameBase64: frame, screenReady: true }, token);
      } catch { /* best-effort screen frame streaming */ }
    }, SCREEN_STREAM_INTERVAL_MS);

    if (aiProctoringEnabled && effectivePolicy.audioMonitoring) startAudioMonitor(sid, token);
  }, [captureScreenFrame, handleScreenTrackEnded, scheduleAnalysisTick, startAudioMonitor, startHeartbeat, startWebcamWatchdog, aiProctoringEnabled, effectivePolicy.audioMonitoring]);

  const stopAnalysisLoop = useCallback(() => {
    if (analysisIntervalRef.current) clearInterval(analysisIntervalRef.current);
    if (analysisTimeoutRef.current) clearTimeout(analysisTimeoutRef.current);
    if (heartbeatIntervalRef.current) clearInterval(heartbeatIntervalRef.current);
    if (screenStreamingRef.current) clearInterval(screenStreamingRef.current);
    if (webcamWatchdogRef.current) clearInterval(webcamWatchdogRef.current);
    stopAudioMonitor();
    analysisIntervalRef.current = null;
    analysisTimeoutRef.current = null;
    heartbeatIntervalRef.current = null;
    screenStreamingRef.current = null;
    webcamWatchdogRef.current = null;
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
    // Virtual unblock events: a join/restart was allowed (by instructor override or
    // rejoin). These must NOT clobber the student's status with a stale terminal
    // value (e.g. TERMINATED) — instead surface a non-terminal restart signal to the
    // page so it can navigate the student to the start flow.
    // V062: the only unblock publisher emits REJOIN_UNBLOCKED_BY_INSTRUCTOR
    // (legacyEvent REJOIN_ALLOWED); REATTEMPT_ALLOWED / OVERRIDE_UPDATED::ALLOW_REATTEMPT
    // are legacy and have no publisher.
    const isUnblock = event === 'REJOIN_UNBLOCKED_BY_INSTRUCTOR'
      || event === 'REJOIN_ALLOWED';
    // Always extract remainingMinutes from session status updates — this keeps
    // the student's countdown timer in sync with the server-authoritative deadline
    // (including any time extensions granted mid-exam).
    if (data?.remainingMinutes != null && typeof data.remainingMinutes === 'number') {
      setRemainingMinutes(data.remainingMinutes);
    }
    // The absolute deadline is authoritative for the countdown (extensions,
    // resumes and status polls all carry it).
    if (data?.deadlineEpochMs != null && typeof data.deadlineEpochMs === 'number' && data.deadlineEpochMs > 0) {
      setExamDeadlineAt(data.deadlineEpochMs);
    }
    if (event === 'TIME_EXTENSION_GRANTED') {
      // Surface a non-blocking notification so the student knows their time was
      // extended. The remainingMinutes update above already recalibrates the timer.
      onWarning?.({
        ...data,
        message: data?.message || 'Your exam time has been extended by ' + (data?.extensionMinutes ?? '') + ' minutes.',
        warningType: 'TIME_EXTENSION',
      });
    } else if (event === 'WARNING' || event === 'SESSION_WARNING') {
      onWarning?.(data);
    } else if (event === 'FLAGGED') {
      onWarning?.({ ...data, warningType: 'INSTRUCTOR_FLAG' });
    } else if (event === 'VIOLATION' || event === 'VIOLATION_DETECTED') {
      onViolation?.(data);
    } else if (isUnblock) {
      setStatus('REJOIN_ALLOWED');
      onStatusChange?.(data);
    } else if (event === 'REJECTED' || event === 'INVALIDATED' || event === 'TERMINATED_BY_INSTRUCTOR' || event === 'SESSION_TERMINATED') {
      // Explicit terminal states from instructor actions — ensure student sees the
      // actual terminal status immediately rather than relying on the generic path.
      const terminalStatus = event === 'REJECTED' ? 'REJECTED'
        : event === 'INVALIDATED' ? 'INVALIDATED'
        : 'TERMINATED';
      setStatus(terminalStatus);
      onStatusChange?.({ ...data, status: terminalStatus });
    } else if (data.status) {
      setStatus(data.status);
      onStatusChange?.(data);
    }
  }, [onViolation, onWarning, onStatusChange]);

  const sessionId = session?.sessionId;

  useWebSocket({
    enabled: !!sessionId,
    subscriptions: sessionId
      ? [{ destination: `/topic/proctoring/session/${sessionId}/status`, callback: handleWsMessage }]
      : [],
  });

  const startSession = useCallback(async (options = {}) => {
    if (!assessmentId) return false;
    setStatus('STARTING');
    setSetupError(null);
    setIdentityVerification({ verified: null, confidence: null, threshold: null, quality: null, errorCode: null, errorMessage: null, profileSimilarity: null });
    try {
      const screenShareEnabled = policy?.screenSharingRequired === true
        || policy?.screenMonitoring === true
        || policy?.optionalScreenSharingRequired === true;
      if (aiProctoringEnabled) {
        if (!await initWebcam()) { setStatus('WEBCAM_DENIED'); return false; }
        // For screen share: try to initialize if available or requested.
        // Don't hard-abort the wizard at step 0 if user hasn't shared screen yet,
        // because the wizard has a dedicated screen-sharing step right after camera.
        if (options?.requireScreenShare) {
          if (!await initScreenShare()) { releaseAllMediaStreams(); setStatus('MEDIA_SETUP_REQUIRED'); return false; }
        } else {
          const shared = getMediaSessionSnapshot();
          if (shared?.screen?.stream) await initScreenShare();
        }
      } else if (screenShareEnabled || webcamMonitoringEnabled) {
        // Non-AI mode: initialize media according to what the instructor enabled
        // (screen share and/or webcam). Webcam frames are still streamed to the
        // monitor but never AI-analyzed. Webcam init is best-effort — a non-AI
        // session must not hard-block a student who has no camera.
        if (webcamMonitoringEnabled) await initWebcam();
        if (options?.requireScreenShare && screenShareEnabled) {
          if (!await initScreenShare()) { releaseAllMediaStreams(); setStatus('MEDIA_SETUP_REQUIRED'); return false; }
        } else if (screenShareEnabled) {
          const shared = getMediaSessionSnapshot();
          if (shared?.screen?.stream) await initScreenShare();
        }
      }

      const data = await startProctoringSession(assessmentId, {
        studentId,
        webcamReady: !!streamRef.current,
        screenReady: !!screenStreamRef.current,
        ...buildDeviceContext(),
      });
      setSession(data);
      // The session is created in the "setup complete, ready to launch" state.
      // There is no instructor approval step to wait for any more.
      setStatus(data.status || 'APPROVED');

      // Persist the running session so a page refresh resumes the exam instead of
      // losing the in-flight proctoring session + timer (M15).
      try {
        const payload = {
          sessionId: data.sessionId ?? data.id,
          assessmentId,
          sessionToken: data.sessionToken,
          remainingMinutes: data.remainingMinutes ?? null,
        };
        sessionStorage.setItem("proctoring_session", JSON.stringify(payload));
        if (data.sessionToken) {
          sessionStorage.setItem("proctoring_session_token", data.sessionToken);
        }
      } catch { /* storage unavailable — non-fatal */ }

      if (!aiProctoringEnabled) return true;

      setStatus('VERIFYING_IDENTITY');
      await new Promise((r) => setTimeout(r, FACE_CAPTURE_STABILIZE_DELAY_MS));
      return true;
    } catch (err) {
      const rawMessage = err?.response?.data?.message || err?.message || '';
      // If active session already exists, attempt recovery of our own session
      if (rawMessage.includes('ACTIVE_ASSESSMENT_SESSION_EXISTS')) {
        try {
          const active = await getMyActiveSession(assessmentId);
          if (active && active.sessionId) {
            setSession(active);
            setStatus(active.status || 'APPROVED');
            return true;
          }
        } catch { /* fall through to error */ }
      }
      // Single-device lock: the backend rejects a second start while an attempt is
      // already bound to another device/tab. Surface a clear message (the resume
      // path, /sessions/status with the running sessionId, transparently reopens
      // the in-flight exam on THIS device once it is identified).
      setSetupError(
        rawMessage.includes('ACTIVE_ASSESSMENT_SESSION_EXISTS')
          ? 'An assessment is already in progress on another device or tab. ' +
            'Continue there, or close that window and restart after it ends.'
          : rawMessage || 'Setup failed. Please check the details and retry.',
      );
      setStatus(rawMessage.includes('ACTIVE_ASSESSMENT_SESSION_EXISTS') ? 'ALREADY_ACTIVE' : 'ERROR');
      return false;
    }
  }, [assessmentId, studentId, aiProctoringEnabled, policy, initWebcam, initScreenShare, buildDeviceContext, webcamMonitoringEnabled]);

  const captureAndVerifyIdentity = useCallback(async () => {
    const sid = session?.sessionId;
    if (!sid || capturing) return false;
    setCapturing(true);
    try {
      let frame = await captureBestFaceFrame();
      if (!frame) frame = captureFrame();
      if (!frame) {
        setIdentityVerification({ verified: false, confidence: null, threshold: null, quality: null, errorCode: 'FACE_CAPTURE_FAILED', errorMessage: 'No frame could be captured from the camera. Please retry.' });
        setStatus('IDENTITY_CHECK_FAILED');
        return false;
      }
      const registration = await Promise.race([
        registerFace(sid, frame),
        new Promise((_, reject) =>
          setTimeout(() => reject(new Error('Identity verification timed out. Please retry.')), 25000),
        ),
      ]);
      const confidence = Number(registration?.faceConfidence ?? registration?.confidence ?? 0);
      const threshold = Number(registration?.confidenceThreshold ?? registration?.threshold ?? 0.35);
      const errorCode = registration?.errorCode ?? null;
      const errorMessage = registration?.message ?? null;
      const profileSimilarity = registration?.profileSimilarity != null
        ? Number(registration.profileSimilarity)
        : null;
      // Trust the backend's identity-verification decision when it is provided
      // explicitly. Only fall back to a raw confidence check when the field is
      // absent (legacy/non-AI path) — never let a high face-DETECTION confidence
      // override an identity MISMATCH.
      const verified = typeof registration?.identityVerified === 'boolean'
        ? registration.identityVerified
        : (confidence >= threshold && confidence > 0);
      setIdentityVerification({ verified, confidence, threshold, quality: null, errorCode, errorMessage, profileSimilarity });
      if (!verified) {
        setStatus('IDENTITY_CHECK_FAILED');
        return false;
      }
      setStatus(session?.status || 'APPROVED');
      return true;
    } catch (err) {
      setIdentityVerification({ verified: false, confidence: null, threshold: null, quality: null, errorCode: 'RETRY_FAILED', errorMessage: err?.message || 'Identity verification failed. Please retry.' });
      setStatus('IDENTITY_CHECK_FAILED');
      return false;
    } finally {
      setCapturing(false);
    }
  }, [session, capturing, captureFrame, captureBestFaceFrame]);

  const startExamSession = useCallback(async (options = {}) => {
    const { startAnalysis = true } = options;
    const targetId = existingSessionId || session?.sessionId;
    if (!targetId) return startSession();
    if (aiProctoringEnabled || webcamMonitoringEnabled) await initWebcam();
    const screenShareEnabled = policy?.screenSharingRequired === true
      || policy?.screenMonitoring === true
      || policy?.optionalScreenSharingRequired === true;
    if (screenShareEnabled && !screenReady) await initScreenShare();
    if (screenShareEnabled && screenStreamRef.current) {
      const [track] = screenStreamRef.current.getVideoTracks();
      screenTrackRef.current = track || null;
      if (track) track.onended = handleScreenTrackEnded;
    }

    if (!sessionToken) {
      const data = await startProctoringExam(targetId);
      setSession((prev) => ({ ...prev, ...data }));
      setSessionToken(data.sessionToken);
      // Persist the minted token so a reload of the exam page can resume with it
      // and AuthProvider keeps suppressing the inactivity sign-out while the
      // paper is running (the token is never returned by a GET endpoint).
      try {
        sessionStorage.setItem("proctoring_session", JSON.stringify({
          sessionId: targetId,
          assessmentId,
          sessionToken: data.sessionToken ?? null,
          remainingMinutes: data.remainingMinutes ?? null,
          deadlineEpochMs: data.deadlineEpochMs ?? null,
        }));
        if (data.sessionToken) {
          sessionStorage.setItem("proctoring_session_token", data.sessionToken);
        }
      } catch { /* storage unavailable — non-fatal */ }
      setStatus(data.status || 'IN_PROGRESS');
      if (data.remainingMinutes != null) setRemainingMinutes(data.remainingMinutes);
      if (data.deadlineEpochMs != null) setExamDeadlineAt(data.deadlineEpochMs);
      if (startAnalysis) startAnalysisLoop(targetId, data.sessionToken);
      // Always send the first heartbeat immediately so the backend's heartbeat
      // timeout cannot terminate the session during a pre-exam countdown /
      // overview before the full analysis loop starts.
      else if (data.sessionToken) startHeartbeat(targetId, data.sessionToken);
    } else {
      // Resuming with a pre-minted token (navigated straight from setup with the
      // sessionToken in route state): the hook's session state is still null here.
      // Seed it so WS subscription, readiness, media-status reporting and the
      // end-of-exam HTTP end call all key off a real sessionId.
      setSession((prev) =>
        prev?.sessionId
          ? prev
          : { sessionId: targetId, sessionToken, status: 'IN_PROGRESS' },
      );
      setStatus((prev) => (prev === 'IDLE' ? 'IN_PROGRESS' : prev));
      if (startAnalysis) startAnalysisLoop(targetId, sessionToken);
      // Keep the session alive during the pre-exam overview even when the
      // analysis loop is deferred (startAnalysis:false).
      else startHeartbeat(targetId, sessionToken);
    }
    return true;
  }, [assessmentId, existingSessionId, session, sessionToken, startSession, aiProctoringEnabled, policy, screenReady, initWebcam, initScreenShare, handleScreenTrackEnded, startAnalysisLoop, startHeartbeat, webcamMonitoringEnabled]);

  // One end request at a time: the confirmation modal, a forced-exit WS event and
  // the heartbeat poll can all decide to end the same session simultaneously.
  const endInFlightRef = useRef(false);

  const endSession = useCallback(async (reason) => {
    // Duplicate-exit guard: the confirmation modal, a forced-exit WS event and the
    // heartbeat poll can all decide to end the same session at once. The backend is
    // idempotent too, but only one request should ever leave this client.
    if (endInFlightRef.current) return;
    endInFlightRef.current = true;
    stopAnalysisLoop();
    releaseAllMediaStreams();
    try {
      if (session?.sessionId) {
        try { await endProctoringSession(session.sessionId, reason); } catch { /* ignore */ }
      }
    } finally {
      // Released once the request has settled (success or failure), so a genuine
      // retry after a network error still works while concurrent duplicates stay out.
      endInFlightRef.current = false;
    }
    try {
      sessionStorage.removeItem("proctoring_session");
      sessionStorage.removeItem("proctoring_session_token");
    } catch { /* storage unavailable */ }
    setStatus('ENDED');
    setSession(null);
    setSessionToken(null);
    setIdentityVerification({ verified: null, confidence: null, threshold: null, quality: null, errorCode: null, errorMessage: null, profileSimilarity: null });
    setIdentityLive({ verified: null, confidence: null, lastCheckAt: null });
  }, [session, stopAnalysisLoop]);

  useEffect(() => {
    if (!existingSessionId || !enabled) return;
    let cancelled = false;
    (async () => {
      try {
        const data = await getSessionStatus(existingSessionId);
        if (!cancelled) {
          setStatus(data?.status || 'APPROVED');
          if (data?.remainingMinutes != null) setRemainingMinutes(data.remainingMinutes);
          if (data?.deadlineEpochMs != null) setExamDeadlineAt(data.deadlineEpochMs);
        }
      } catch { if (!cancelled) setStatus('MEDIA_SETUP_REQUIRED'); }
    })();
    return () => { cancelled = true; };
  }, [existingSessionId, enabled]);

  useEffect(() => {
    return () => { stopAnalysisLoop(); };
  }, [stopAnalysisLoop]);

  const retryIdentityVerification = useCallback(async () => {
    setIdentityVerification({ verified: null, confidence: null, threshold: null, quality: null, errorCode: null, errorMessage: null, profileSimilarity: null });
    setStatus('VERIFYING_IDENTITY');
    return true;
  }, []);

  const secureContext = typeof window === 'undefined' || window.isSecureContext ||
    ['localhost', '127.0.0.1', '::1'].includes(window.location?.hostname);

  return {
    session, sessionToken, status, streamHealth: aiProctoringEnabled
      ? (webcamReady && screenReady && session?.sessionId ? 'HEALTHY' : 'OFFLINE')
      : (session?.sessionId ? 'HEALTHY' : 'OFFLINE'),
    webcamReady, screenReady, secureContext,
    monitoringReady: aiProctoringEnabled ? webcamReady && screenReady && !!session?.sessionId : !!session?.sessionId,
    mediaSupport: useMemo(() => ({
      webcam: typeof navigator !== 'undefined' && !!navigator.mediaDevices?.getUserMedia,
      screen: typeof navigator !== 'undefined' && !!navigator.mediaDevices?.getDisplayMedia,
    }), []),
    mediaErrors, setupError, identityVerification, identityLive, retryIdentityVerification,
    remainingMinutes, examDeadlineAt, startSession, startExamSession, startAnalysisLoop, endSession, videoRef,
    canvasRef,
    attachVideoRef, captureAndVerifyIdentity, capturing, profilePhotoUrl,
    initScreenShare,
  };
}
