import { useEffect, useRef, useCallback, useState, useMemo } from 'react';
import {
  startProctoringSession,
  registerFace,
  analyzeFrame,
  startApprovedSession,
  endProctoringSession,
  getSessionStatus,
  heartbeat,
} from '../features/proctoring/proctoringService';
import useWebSocket from './useWebSocket';

const CAPTURE_INTERVAL_MS = 3000; // send a frame every 3 seconds
const HEARTBEAT_INTERVAL_MS = 10000;

/**
 * useProctoring - manages webcam capture, face registration, and
 * periodic frame analysis for a proctored exam session.
 */
export default function useProctoring({
  assessmentId,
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
  const [mediaErrors, setMediaErrors] = useState({ webcam: null });
  const videoRef = useRef(null);
  const canvasRef = useRef(null);
  const streamRef = useRef(null);
  const intervalRef = useRef(null);
  const heartbeatRef = useRef(null);
  const frameCounterRef = useRef(0);
  const startExamInFlightRef = useRef(false);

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
        video: { width: 640, height: 480, facingMode: 'user' },
        audio: true,
      });
      streamRef.current = stream;
      if (videoRef.current) {
        videoRef.current.srcObject = stream;
      }
      setWebcamReady(true);
      setMediaErrors({ webcam: null });
      return true;
    } catch (err) {
      console.error('Webcam access denied:', err);
      setWebcamReady(false);
      setMediaErrors({
        webcam: {
          message: err?.message || 'Unable to access camera. Please allow permissions and retry.',
          code: err?.name || 'WEBCAM_ERROR',
        },
      });
      return false;
    }
  }, []);

  const stopWebcam = useCallback(() => {
    streamRef.current?.getTracks().forEach((t) => t.stop());
    streamRef.current = null;
    setWebcamReady(false);
  }, []);

  const captureFrame = useCallback(() => {
    const video = videoRef.current;
    const canvas = canvasRef.current;
    if (!video || !canvas || video.readyState < 2) return null;

    canvas.width = video.videoWidth;
    canvas.height = video.videoHeight;
    const ctx = canvas.getContext('2d');
    ctx.drawImage(video, 0, 0);
    return canvas.toDataURL('image/jpeg', 0.6).split(',')[1];
  }, []);

  const startAnalysisLoop = useCallback(
    (sid, token) => {
      if (intervalRef.current) clearInterval(intervalRef.current);
      if (heartbeatRef.current) clearInterval(heartbeatRef.current);

      intervalRef.current = setInterval(async () => {
        const frame = captureFrame();
        if (!frame) return;

        frameCounterRef.current += 1;
        try {
          await analyzeFrame(sid, token, frame, `frame-${frameCounterRef.current}`, Date.now());
        } catch {
          // ignore frame analysis failures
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
    },
    [captureFrame]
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
  }, []);

  const startSession = useCallback(async () => {
    if (!assessmentId) return false;
    setStatus('STARTING');

    try {
      const camOk = await initWebcam();
      if (!camOk) {
        setStatus('WEBCAM_DENIED');
        return false;
      }

      const data = await startProctoringSession(assessmentId);
      setSession(data);
      setStatus(data.status || 'PENDING_APPROVAL');

      await new Promise((r) => setTimeout(r, 1000));
      const face = captureFrame();
      if (face) {
        await registerFace(data.sessionId, face);
      }
      return true;
    } catch (err) {
      console.error('Failed to start proctoring session:', err);
      setStatus('ERROR');
      return false;
    }
  }, [assessmentId, initWebcam, captureFrame]);

  const startExamSession = useCallback(async () => {
    if (startExamInFlightRef.current) return false;
    startExamInFlightRef.current = true;

    try {
      const targetSessionId = existingSessionId || session?.sessionId;

      if (!targetSessionId) {
        return startSession();
      }

      const camOk = webcamReady || (await initWebcam());
      if (!camOk) {
        setStatus('MEDIA_SETUP_REQUIRED');
        return false;
      }

      if (sessionToken) {
        return true;
      }

      const data = await startApprovedSession(targetSessionId);
      setSession((prev) => prev || { sessionId: targetSessionId });
      setSessionToken(data.sessionToken);
      setStatus(data.status || 'IN_PROGRESS');
      startAnalysisLoop(targetSessionId, data.sessionToken);
      return true;
    } catch {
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
    initWebcam,
    sessionToken,
    startAnalysisLoop,
  ]);

  const endSession = useCallback(async () => {
    stopAnalysisLoop();
    stopWebcam();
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
  }, [session, stopAnalysisLoop, stopWebcam]);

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
      setStatus('RESUMING');

      const camOk = await initWebcam();
      if (!camOk || cancelled) {
        setStatus('MEDIA_SETUP_REQUIRED');
        return;
      }

      setStatus('APPROVED');
    };

    resumeSession();

    return () => {
      cancelled = true;
    };
  }, [existingSessionId, enabled, initWebcam, startAnalysisLoop]);

  useEffect(() => {
    return () => {
      stopAnalysisLoop();
      stopWebcam();
    };
  }, [stopAnalysisLoop, stopWebcam]);

  const secureContext =
    typeof window === 'undefined'
      ? true
      : window.isSecureContext ||
        window.location.hostname === 'localhost' ||
        window.location.hostname === '127.0.0.1';

  const mediaSupport = useMemo(
    () => ({
      webcam: typeof navigator !== 'undefined' && !!navigator.mediaDevices?.getUserMedia,
    }),
    []
  );

  const monitoringReady = webcamReady && !!(existingSessionId || session?.sessionId);
  const streamHealth = webcamReady ? 'HEALTHY' : 'OFFLINE';

  return {
    session,
    status,
    streamHealth,
    webcamReady,
    monitoringReady,
    secureContext,
    mediaSupport,
    mediaErrors,
    startSession,
    startExamSession,
    endSession,
    videoRef,
    canvasRef,
  };
}
