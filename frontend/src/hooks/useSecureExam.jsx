<<<<<<< Updated upstream
import { useEffect, useRef, useCallback, useState } from 'react';
import { reportViolation, updateMediaStatus } from '../features/proctoring/proctoringService';

const RISK_TERMINATION_THRESHOLD = 100;
const EVENT_COOLDOWN_MS = 1200;
const TAB_SWITCH_TERMINATION_COUNT = 3;
const INACTIVITY_TIMEOUT_MS = 120000;
const HARD_TERMINATION_EVENT_MAP = {
  'tab-switch': 'TAB_SWITCH_DETECTED',
  'window-blur': 'WINDOW_BLUR_DETECTED',
  'fullscreen-exit': 'FULLSCREEN_EXIT_DETECTED',
  'multi-tab': 'MULTI_TAB_DETECTED',
  'unload-attempt': 'UNLOAD_ATTEMPT_DETECTED',
  'inactivity-timeout': 'INACTIVITY_TIMEOUT',
};

const SECURITY_EVENT_CONFIG = {
  'tab-switch': { category: 'violation', severity: 'MEDIUM', riskDelta: 14, pattern: 'focus-loss' },
  'window-blur': { category: 'warning', severity: 'LOW', riskDelta: 8, pattern: 'focus-loss' },
  'fullscreen-exit': { category: 'warning', severity: 'LOW', riskDelta: 10, pattern: 'fullscreen' },
  'multi-tab': { category: 'violation', severity: 'HIGH', riskDelta: 28, pattern: 'multi-tab' },
  'devtools-open': { category: 'violation', severity: 'HIGH', riskDelta: 24, pattern: 'devtools' },
  devtools: { category: 'warning', severity: 'LOW', riskDelta: 10, pattern: 'devtools' },
  clipboard: { category: 'warning', severity: 'LOW', riskDelta: 4, pattern: 'clipboard' },
  contextmenu: { category: 'warning', severity: 'LOW', riskDelta: 4, pattern: 'right-click' },
  keyboard: { category: 'warning', severity: 'LOW', riskDelta: 6, pattern: 'restricted-keys' },
  'recording-tool': { category: 'violation', severity: 'HIGH', riskDelta: 20, pattern: 'capture-device' },
  'unload-attempt': { category: 'violation', severity: 'MEDIUM', riskDelta: 12, pattern: 'exit-attempt' },
};

const normalizeBackendViolationType = (type, category) => {
  const normalized = String(type || 'UNKNOWN')
    .trim()
    .toUpperCase()
    .replace(/[^A-Z0-9]+/g, '_')
    .replace(/^_+|_+$/g, '');
  if (category === 'warning') {
    return normalized.startsWith('WARNING_') ? normalized : `WARNING_${normalized}`;
  }
  return normalized;
};

const getEventConfig = (type) => {
  const key = String(type || '').trim().toLowerCase();
  return SECURITY_EVENT_CONFIG[key] || {
    category: 'violation',
    severity: 'MEDIUM',
    riskDelta: 8,
    pattern: 'generic',
  };
};

/**
 * useSecureExam – enforces anti-cheating measures during a secure assessment.
 *
 * Features:
 *  - Full-screen mode request
 *  - Copy/paste/cut disabled
 *  - Right-click disabled
 *  - Tab-switching / visibility-change detection
 *  - Keyboard-shortcut restriction (Ctrl+C/V/P/S/U, F12, etc.)
 *  - Fullscreen-exit detection
 *  - Reports violations to backend when sessionId is provided
 *
 * @param {Object}   options
 * @param {boolean}  options.enabled   – whether security is active
 * @param {function} options.onViolation – callback with { type, message } on breach
 * @param {function} options.onWarning – callback with warning guidance payload
 * @param {function} options.onRiskUpdate – callback with cumulative risk snapshot
 * @param {function} options.onTerminate – callback with { reason, count } for hard-stop conditions
 * @param {string}   options.sessionId  – proctoring session ID for backend reporting
 * @param {string|number} options.assessmentId – assessment id for single-tab exam lock
 * @returns {{ requestFullscreen, exitFullscreen, violations, riskScore, warningCount, violationCount }}
 */
export default function useSecureExam({
  enabled = true,
  onViolation,
  onWarning,
  onRiskUpdate,
  onTerminate,
  sessionId,
  assessmentId,
} = {}) {
  const [violations, setViolations] = useState([]);
  const [riskScore, setRiskScore] = useState(0);
  const [warningCount, setWarningCount] = useState(0);
  const [violationCount, setViolationCount] = useState(0);
  const tabLockIdRef = useRef(null);
  const terminatedRef = useRef(false);
  const eventCooldownRef = useRef({});
  const riskScoreRef = useRef(0);
  const warningCountRef = useRef(0);
  const violationCountRef = useRef(0);
  const tabSwitchCountRef = useRef(0);
  const inactivityTimerRef = useRef(null);

  const sessionIdRef = useRef(sessionId);
  useEffect(() => {
    sessionIdRef.current = sessionId;
  }, [sessionId]);

  const assessmentKey = assessmentId != null ? String(assessmentId) : 'global';
  const tabLockStorageKey = `secure-exam-lock:${assessmentKey}`;

  const pushTerminationToBackend = useCallback((policyReason) => {
    if (!sessionIdRef.current || !policyReason) return;
    updateMediaStatus(sessionIdRef.current, {
      reason: policyReason,
    }).catch(() => {});
  }, []);

  const triggerTermination = useCallback((reason, policyReason = null) => {
    if (terminatedRef.current) return;
    terminatedRef.current = true;
    pushTerminationToBackend(policyReason);
    onTerminate?.({
      reason,
      policyReason,
      riskScore: riskScoreRef.current,
      warningCount: warningCountRef.current,
      violationCount: violationCountRef.current,
    });
  }, [onTerminate, pushTerminationToBackend]);

  const registerSecurityEvent = useCallback((type, message, context = {}) => {
    if (terminatedRef.current) {
      return;
    }

    const key = String(type || '').trim().toLowerCase();
    const now = Date.now();
    const lastAt = eventCooldownRef.current[key] || 0;
    if (now - lastAt < EVENT_COOLDOWN_MS) {
      return;
    }
    eventCooldownRef.current[key] = now;

    const config = getEventConfig(type);
    const nextRisk = Math.min(RISK_TERMINATION_THRESHOLD, riskScoreRef.current + config.riskDelta);
    riskScoreRef.current = nextRisk;
    setRiskScore(nextRisk);

    if (config.category === 'warning') {
      warningCountRef.current += 1;
      setWarningCount(warningCountRef.current);
    } else {
      violationCountRef.current += 1;
      setViolationCount(violationCountRef.current);
    }

    const payload = {
      type: key,
      category: config.category,
      severity: config.severity,
      riskDelta: config.riskDelta,
      riskScore: nextRisk,
      warningCount: warningCountRef.current,
      violationCount: violationCountRef.current,
      message,
      pattern: config.pattern,
      timestamp: new Date(now).toISOString(),
      ...context,
    };

    if (key === 'tab-switch') {
      tabSwitchCountRef.current += 1;
      payload.tabSwitchCount = tabSwitchCountRef.current;
    }

    setViolations((prev) => [...prev, payload]);

    if (config.category === 'warning') {
      onWarning?.(payload);
    } else {
      onViolation?.(payload);
    }
    onRiskUpdate?.(payload);

    if (sessionIdRef.current) {
      const backendViolationType = normalizeBackendViolationType(key, config.category);
      const details = JSON.stringify({
        message,
        category: config.category,
        pattern: config.pattern,
        riskDelta: config.riskDelta,
        cumulativeRisk: nextRisk,
        tabSwitchCount: tabSwitchCountRef.current,
        ...context,
      });
      reportViolation({
        sessionId: sessionIdRef.current,
        violationType: backendViolationType,
        severity: config.severity,
        confidence: 1,
        details,
        detectedAt: payload.timestamp,
      }).catch(() => {});
    }

    const policyReason = HARD_TERMINATION_EVENT_MAP[key] || null;

    if (policyReason) {
      triggerTermination(`policy-${key}`, policyReason);
      return;
    }

    if (key === 'tab-switch' && tabSwitchCountRef.current >= TAB_SWITCH_TERMINATION_COUNT) {
      triggerTermination('repeated-tab-switch', 'TAB_SWITCH_DETECTED');
      return;
    }

    if (nextRisk >= RISK_TERMINATION_THRESHOLD) {
      triggerTermination('risk-threshold-reached', 'INACTIVITY_TIMEOUT');
    }
  }, [onViolation, onWarning, onRiskUpdate, triggerTermination]);

  // ── Fullscreen helpers ──────────────────────────────────────
  const requestFullscreen = useCallback(() => {
    const el = document.documentElement;
    const rfs =
      el.requestFullscreen ||
      el.webkitRequestFullscreen ||
      el.msRequestFullscreen;
    if (rfs) rfs.call(el).catch(() => {});
  }, []);

  const exitFullscreen = useCallback(() => {
    const efs =
      document.exitFullscreen ||
      document.webkitExitFullscreen ||
      document.msExitFullscreen;
    if (efs && document.fullscreenElement) efs.call(document).catch(() => {});
  }, []);

  useEffect(() => {
    if (!enabled) return;

    if (!tabLockIdRef.current) {
      tabLockIdRef.current = globalThis.crypto?.randomUUID?.()
        || `tab-${Date.now()}-${Math.random().toString(36).slice(2)}`;
    }
    const tabId = tabLockIdRef.current;

    const now = Date.now();
    const existingLock = localStorage.getItem(tabLockStorageKey);
    if (existingLock) {
      try {
        const parsed = JSON.parse(existingLock);
        const isSameTab = parsed?.tabId === tabId;
        const fresh = now - Number(parsed?.updatedAt || 0) < 12000;
        if (!isSameTab && fresh) {
          const notifyTimer = window.setTimeout(() => {
            registerSecurityEvent('multi-tab', 'Multiple tabs/windows detected');
          }, 0);
          return () => window.clearTimeout(notifyTimer);
        }
      } catch {
        // ignore malformed lock and overwrite below
      }
    }

    const writeTabLock = () => {
      localStorage.setItem(tabLockStorageKey, JSON.stringify({
        tabId,
        updatedAt: Date.now(),
      }));
    };

    writeTabLock();
    const heartbeat = window.setInterval(writeTabLock, 5000);

    const resetInactivityTimer = () => {
      if (inactivityTimerRef.current) {
        window.clearTimeout(inactivityTimerRef.current);
      }
      inactivityTimerRef.current = window.setTimeout(() => {
        registerSecurityEvent('inactivity-timeout', 'No activity detected for allowed duration');
      }, INACTIVITY_TIMEOUT_MS);
    };

    resetInactivityTimer();

    // ── Copy / Cut / Paste ─────────────────────────────────
    // Allow clipboard within the code editor (textarea, input, Monaco)
    const blockClipboard = (e) => {
      const tag = e.target?.tagName?.toLowerCase();
      const isEditable = tag === 'textarea' || tag === 'input'
        || e.target?.isContentEditable
        || e.target?.closest?.('.monaco-editor');
      if (isEditable) return; // allow clipboard inside the editor
      e.preventDefault();
      registerSecurityEvent('clipboard', `${e.type} action blocked`);
    };

    // ── Right-click ────────────────────────────────────────
    const blockContextMenu = (e) => {
      e.preventDefault();
      registerSecurityEvent('contextmenu', 'Right-click blocked');
    };

    // ── Tab / visibility change ────────────────────────────
    const handleVisibilityChange = () => {
      if (document.hidden) {
        registerSecurityEvent('tab-switch', 'Browser tab switch detected');
      }
    };

    const handleBlur = () => {
      registerSecurityEvent('window-blur', 'Window lost focus');
    };

    // ── Fullscreen exit ────────────────────────────────────
    const handleFullscreenChange = () => {
      if (!document.fullscreenElement) {
        registerSecurityEvent('fullscreen-exit', 'Exited fullscreen mode');
        requestFullscreen();
      }
    };

    // ── Keyboard shortcuts ─────────────────────────────────
    const restrictedKeys = (e) => {
      // Allow Ctrl+C/V/X inside the code editor (textarea, input, Monaco)
      const tag = e.target?.tagName?.toLowerCase();
      const isEditable = tag === 'textarea' || tag === 'input'
        || e.target?.isContentEditable
        || e.target?.closest?.('.monaco-editor');

      const isClipboardKey = e.ctrlKey && ['c', 'v', 'x'].includes(e.key.toLowerCase());
      if (isEditable && isClipboardKey) return; // allow within editor

      const blocked =
        // Ctrl+C, Ctrl+V, Ctrl+X, Ctrl+P, Ctrl+S, Ctrl+U, Ctrl+Shift+I
        (e.ctrlKey && ['c', 'v', 'x', 'p', 's', 'u'].includes(e.key.toLowerCase())) ||
        (e.ctrlKey && e.shiftKey && ['i', 'j', 'c', 'k'].includes(e.key.toLowerCase())) ||
        // F12, F5
        ['F12', 'F5'].includes(e.key) ||
        // Alt+Tab cannot be prevented, but flag Alt usage
        (e.altKey && ['Tab', 'F4'].includes(e.key));

      if (blocked) {
        e.preventDefault();
        e.stopPropagation();
        registerSecurityEvent('keyboard', `Blocked key combo: ${e.ctrlKey ? 'Ctrl+' : ''}${e.shiftKey ? 'Shift+' : ''}${e.key}`);
      }
    };

    const handleStorage = (e) => {
      if (e.key !== tabLockStorageKey || !e.newValue) return;
      try {
        const parsed = JSON.parse(e.newValue);
        if (parsed?.tabId && parsed.tabId !== tabId) {
          registerSecurityEvent('multi-tab', 'Multiple tabs/windows detected');
        }
      } catch {
        // ignore malformed lock writes
      }
    };

    const detectDevtoolsOpen = () => {
      const widthGap = window.outerWidth - window.innerWidth;
      const heightGap = window.outerHeight - window.innerHeight;
      const likelyOpen = widthGap > 160 || heightGap > 160;
      if (likelyOpen) {
        registerSecurityEvent('devtools-open', 'Developer tools appear to be open');
      }
    };

    const devtoolsInterval = window.setInterval(detectDevtoolsOpen, 4000);

    const inspectCaptureDevices = async () => {
      if (!navigator.mediaDevices?.enumerateDevices) return;
      try {
        const devices = await navigator.mediaDevices.enumerateDevices();
        const suspicious = devices.some((d) => {
          const label = (d.label || '').toLowerCase();
          return d.kind === 'videoinput' && (
            label.includes('obs')
            || label.includes('xsplit')
            || label.includes('manycam')
            || label.includes('virtual camera')
            || label.includes('snap camera')
            || label.includes('vmix')
          );
        });

        if (suspicious) {
          registerSecurityEvent('recording-tool', 'Potential virtual camera / recording tool detected');
        }
      } catch {
        // device labels can be unavailable without permission; ignore
      }
    };

    inspectCaptureDevices();

    const onBeforeUnload = (e) => {
      e.preventDefault();
      e.returnValue = '';
      registerSecurityEvent('unload-attempt', 'Attempted to refresh/close the exam window');

      const sid = sessionIdRef.current;
      if (!sid) return;

      const endpoint = `/api/proctoring/sessions/${encodeURIComponent(sid)}/media-status`;
      const body = JSON.stringify({ reason: 'BROWSER_CLOSED' });
      if (navigator.sendBeacon) {
        const blob = new Blob([body], { type: 'application/json' });
        navigator.sendBeacon(endpoint, blob);
      } else {
        fetch(endpoint, {
          method: 'PATCH',
          headers: { 'Content-Type': 'application/json' },
          body,
          keepalive: true,
          credentials: 'include',
        }).catch(() => {});
      }
    };

    // ── Attach event listeners ─────────────────────────────
    document.addEventListener('copy', blockClipboard, true);
    document.addEventListener('cut', blockClipboard, true);
    document.addEventListener('paste', blockClipboard, true);
    document.addEventListener('contextmenu', blockContextMenu, true);
    document.addEventListener('visibilitychange', handleVisibilityChange);
    document.addEventListener('fullscreenchange', handleFullscreenChange);
    window.addEventListener('blur', handleBlur);
    document.addEventListener('keydown', restrictedKeys, true);
    window.addEventListener('storage', handleStorage);
    window.addEventListener('beforeunload', onBeforeUnload);
    window.addEventListener('mousemove', resetInactivityTimer, true);
    window.addEventListener('mousedown', resetInactivityTimer, true);
    window.addEventListener('keydown', resetInactivityTimer, true);
    window.addEventListener('touchstart', resetInactivityTimer, true);
    window.addEventListener('scroll', resetInactivityTimer, true);

    // Request fullscreen on mount
    requestFullscreen();

    return () => {
      document.removeEventListener('copy', blockClipboard, true);
      document.removeEventListener('cut', blockClipboard, true);
      document.removeEventListener('paste', blockClipboard, true);
      document.removeEventListener('contextmenu', blockContextMenu, true);
      document.removeEventListener('visibilitychange', handleVisibilityChange);
      document.removeEventListener('fullscreenchange', handleFullscreenChange);
      window.removeEventListener('blur', handleBlur);
      document.removeEventListener('keydown', restrictedKeys, true);
      window.removeEventListener('storage', handleStorage);
      window.removeEventListener('beforeunload', onBeforeUnload);
      window.removeEventListener('mousemove', resetInactivityTimer, true);
      window.removeEventListener('mousedown', resetInactivityTimer, true);
      window.removeEventListener('keydown', resetInactivityTimer, true);
      window.removeEventListener('touchstart', resetInactivityTimer, true);
      window.removeEventListener('scroll', resetInactivityTimer, true);
      window.clearInterval(heartbeat);
      window.clearInterval(devtoolsInterval);
      if (inactivityTimerRef.current) {
        window.clearTimeout(inactivityTimerRef.current);
        inactivityTimerRef.current = null;
      }
      const latestLock = localStorage.getItem(tabLockStorageKey);
      if (latestLock) {
        try {
          const parsed = JSON.parse(latestLock);
          if (parsed?.tabId === tabId) {
            localStorage.removeItem(tabLockStorageKey);
          }
        } catch {
          localStorage.removeItem(tabLockStorageKey);
        }
      }
      exitFullscreen();
    };
  }, [enabled, registerSecurityEvent, requestFullscreen, exitFullscreen, tabLockStorageKey]);

  return {
    requestFullscreen,
    exitFullscreen,
    violations,
    riskScore,
    warningCount,
    violationCount,
  };
}
=======
import { useEffect, useRef, useCallback, useState } from 'react';
import { reportViolation, updateMediaStatus } from '../features/proctoring/proctoringService';

const RISK_TERMINATION_THRESHOLD = 100;
const EVENT_COOLDOWN_MS = 1200;
const TAB_SWITCH_TERMINATION_COUNT = 3;
const INACTIVITY_TIMEOUT_MS = 120000;
const HARD_TERMINATION_EVENT_MAP = {
  'tab-switch': 'TAB_SWITCH_DETECTED',
  'window-blur': 'WINDOW_BLUR_DETECTED',
  'fullscreen-exit': 'FULLSCREEN_EXIT_DETECTED',
  'multi-tab': 'MULTI_TAB_DETECTED',
  'unload-attempt': 'UNLOAD_ATTEMPT_DETECTED',
  'inactivity-timeout': 'INACTIVITY_TIMEOUT',
};

const SECURITY_EVENT_CONFIG = {
  'tab-switch': { category: 'violation', severity: 'MEDIUM', riskDelta: 14, pattern: 'focus-loss' },
  'window-blur': { category: 'warning', severity: 'LOW', riskDelta: 8, pattern: 'focus-loss' },
  'fullscreen-exit': { category: 'warning', severity: 'LOW', riskDelta: 10, pattern: 'fullscreen' },
  'multi-tab': { category: 'violation', severity: 'HIGH', riskDelta: 28, pattern: 'multi-tab' },
  'devtools-open': { category: 'violation', severity: 'HIGH', riskDelta: 24, pattern: 'devtools' },
  devtools: { category: 'warning', severity: 'LOW', riskDelta: 10, pattern: 'devtools' },
  clipboard: { category: 'warning', severity: 'LOW', riskDelta: 4, pattern: 'clipboard' },
  contextmenu: { category: 'warning', severity: 'LOW', riskDelta: 4, pattern: 'right-click' },
  keyboard: { category: 'warning', severity: 'LOW', riskDelta: 6, pattern: 'restricted-keys' },
  'recording-tool': { category: 'violation', severity: 'HIGH', riskDelta: 20, pattern: 'capture-device' },
  'unload-attempt': { category: 'violation', severity: 'MEDIUM', riskDelta: 12, pattern: 'exit-attempt' },
};

const normalizeBackendViolationType = (type, category) => {
  const normalized = String(type || 'UNKNOWN')
    .trim()
    .toUpperCase()
    .replace(/[^A-Z0-9]+/g, '_')
    .replace(/^_+|_+$/g, '');
  if (category === 'warning') {
    return normalized.startsWith('WARNING_') ? normalized : `WARNING_${normalized}`;
  }
  return normalized;
};

const getEventConfig = (type) => {
  const key = String(type || '').trim().toLowerCase();
  return SECURITY_EVENT_CONFIG[key] || {
    category: 'violation',
    severity: 'MEDIUM',
    riskDelta: 8,
    pattern: 'generic',
  };
};

/**
 * useSecureExam – enforces anti-cheating measures during a secure assessment.
 *
 * Features:
 *  - Full-screen mode request
 *  - Copy/paste/cut disabled
 *  - Right-click disabled
 *  - Tab-switching / visibility-change detection
 *  - Keyboard-shortcut restriction (Ctrl+C/V/P/S/U, F12, etc.)
 *  - Fullscreen-exit detection
 *  - Reports violations to backend when sessionId is provided
 *
 * @param {Object}   options
 * @param {boolean}  options.enabled   – whether security is active
 * @param {function} options.onViolation – callback with { type, message } on breach
 * @param {function} options.onWarning – callback with warning guidance payload
 * @param {function} options.onRiskUpdate – callback with cumulative risk snapshot
 * @param {function} options.onTerminate – callback with { reason, count } for hard-stop conditions
 * @param {string}   options.sessionId  – proctoring session ID for backend reporting
 * @param {string|number} options.assessmentId – assessment id for single-tab exam lock
 * @returns {{ requestFullscreen, exitFullscreen, violations, riskScore, warningCount, violationCount }}
 */
export default function useSecureExam({
  enabled = true,
  onViolation,
  onWarning,
  onRiskUpdate,
  onTerminate,
  sessionId,
  assessmentId,
} = {}) {
  const [violations, setViolations] = useState([]);
  const [riskScore, setRiskScore] = useState(0);
  const [warningCount, setWarningCount] = useState(0);
  const [violationCount, setViolationCount] = useState(0);
  const tabLockIdRef = useRef(null);
  const terminatedRef = useRef(false);
  const eventCooldownRef = useRef({});
  const riskScoreRef = useRef(0);
  const warningCountRef = useRef(0);
  const violationCountRef = useRef(0);
  const tabSwitchCountRef = useRef(0);
  const inactivityTimerRef = useRef(null);

  const sessionIdRef = useRef(sessionId);
  useEffect(() => {
    sessionIdRef.current = sessionId;
  }, [sessionId]);

  const assessmentKey = assessmentId != null ? String(assessmentId) : 'global';
  const tabLockStorageKey = `secure-exam-lock:${assessmentKey}`;

  const pushTerminationToBackend = useCallback((policyReason) => {
    if (!sessionIdRef.current || !policyReason) return;
    updateMediaStatus(sessionIdRef.current, {
      reason: policyReason,
    }).catch(() => {});
  }, []);

  const triggerTermination = useCallback((reason, policyReason = null) => {
    if (terminatedRef.current) return;
    terminatedRef.current = true;
    pushTerminationToBackend(policyReason);
    onTerminate?.({
      reason,
      policyReason,
      riskScore: riskScoreRef.current,
      warningCount: warningCountRef.current,
      violationCount: violationCountRef.current,
    });
  }, [onTerminate, pushTerminationToBackend]);

  const registerSecurityEvent = useCallback((type, message, context = {}) => {
    if (terminatedRef.current) {
      return;
    }

    const key = String(type || '').trim().toLowerCase();
    const now = Date.now();
    const lastAt = eventCooldownRef.current[key] || 0;
    if (now - lastAt < EVENT_COOLDOWN_MS) {
      return;
    }
    eventCooldownRef.current[key] = now;

    const config = getEventConfig(type);
    const nextRisk = Math.min(RISK_TERMINATION_THRESHOLD, riskScoreRef.current + config.riskDelta);
    riskScoreRef.current = nextRisk;
    setRiskScore(nextRisk);

    if (config.category === 'warning') {
      warningCountRef.current += 1;
      setWarningCount(warningCountRef.current);
    } else {
      violationCountRef.current += 1;
      setViolationCount(violationCountRef.current);
    }

    const payload = {
      type: key,
      category: config.category,
      severity: config.severity,
      riskDelta: config.riskDelta,
      riskScore: nextRisk,
      warningCount: warningCountRef.current,
      violationCount: violationCountRef.current,
      message,
      pattern: config.pattern,
      timestamp: new Date(now).toISOString(),
      ...context,
    };

    if (key === 'tab-switch') {
      tabSwitchCountRef.current += 1;
      payload.tabSwitchCount = tabSwitchCountRef.current;
    }

    setViolations((prev) => [...prev, payload]);

    if (config.category === 'warning') {
      onWarning?.(payload);
    } else {
      onViolation?.(payload);
    }
    onRiskUpdate?.(payload);

    if (sessionIdRef.current) {
      const backendViolationType = normalizeBackendViolationType(key, config.category);
      const details = JSON.stringify({
        message,
        category: config.category,
        pattern: config.pattern,
        riskDelta: config.riskDelta,
        cumulativeRisk: nextRisk,
        tabSwitchCount: tabSwitchCountRef.current,
        ...context,
      });
      reportViolation({
        sessionId: sessionIdRef.current,
        violationType: backendViolationType,
        severity: config.severity,
        confidence: 1,
        details,
        detectedAt: payload.timestamp,
      }).catch(() => {});
    }

    const policyReason = HARD_TERMINATION_EVENT_MAP[key] || null;

    if (policyReason) {
      triggerTermination(`policy-${key}`, policyReason);
      return;
    }

    if (key === 'tab-switch' && tabSwitchCountRef.current >= TAB_SWITCH_TERMINATION_COUNT) {
      triggerTermination('repeated-tab-switch', 'TAB_SWITCH_DETECTED');
      return;
    }

    if (nextRisk >= RISK_TERMINATION_THRESHOLD) {
      triggerTermination('risk-threshold-reached', 'INACTIVITY_TIMEOUT');
    }
  }, [onViolation, onWarning, onRiskUpdate, triggerTermination]);

  // ── Fullscreen helpers ──────────────────────────────────────
  const requestFullscreen = useCallback(() => {
    const el = document.documentElement;
    const rfs =
      el.requestFullscreen ||
      el.webkitRequestFullscreen ||
      el.msRequestFullscreen;
    if (rfs) rfs.call(el).catch(() => {});
  }, []);

  const exitFullscreen = useCallback(() => {
    const efs =
      document.exitFullscreen ||
      document.webkitExitFullscreen ||
      document.msExitFullscreen;
    if (efs && document.fullscreenElement) efs.call(document).catch(() => {});
  }, []);

  useEffect(() => {
    if (!enabled) return;

    if (!tabLockIdRef.current) {
      tabLockIdRef.current = globalThis.crypto?.randomUUID?.()
        || `tab-${Date.now()}-${Math.random().toString(36).slice(2)}`;
    }
    const tabId = tabLockIdRef.current;

    const now = Date.now();
    const existingLock = localStorage.getItem(tabLockStorageKey);
    if (existingLock) {
      try {
        const parsed = JSON.parse(existingLock);
        const isSameTab = parsed?.tabId === tabId;
        const fresh = now - Number(parsed?.updatedAt || 0) < 12000;
        if (!isSameTab && fresh) {
          const notifyTimer = window.setTimeout(() => {
            registerSecurityEvent('multi-tab', 'Multiple tabs/windows detected');
          }, 0);
          return () => window.clearTimeout(notifyTimer);
        }
      } catch {
        // ignore malformed lock and overwrite below
      }
    }

    const writeTabLock = () => {
      localStorage.setItem(tabLockStorageKey, JSON.stringify({
        tabId,
        updatedAt: Date.now(),
      }));
    };

    writeTabLock();
    const heartbeat = window.setInterval(writeTabLock, 5000);

    const resetInactivityTimer = () => {
      if (inactivityTimerRef.current) {
        window.clearTimeout(inactivityTimerRef.current);
      }
      inactivityTimerRef.current = window.setTimeout(() => {
        registerSecurityEvent('inactivity-timeout', 'No activity detected for allowed duration');
      }, INACTIVITY_TIMEOUT_MS);
    };

    resetInactivityTimer();

    // ── Copy / Cut / Paste ─────────────────────────────────
    // Allow clipboard within the code editor (textarea, input, Monaco)
    const blockClipboard = (e) => {
      const tag = e.target?.tagName?.toLowerCase();
      const isEditable = tag === 'textarea' || tag === 'input'
        || e.target?.isContentEditable
        || e.target?.closest?.('.monaco-editor');
      if (isEditable) return; // allow clipboard inside the editor
      e.preventDefault();
      registerSecurityEvent('clipboard', `${e.type} action blocked`);
    };

    // ── Right-click ────────────────────────────────────────
    const blockContextMenu = (e) => {
      e.preventDefault();
      registerSecurityEvent('contextmenu', 'Right-click blocked');
    };

    // ── Tab / visibility change ────────────────────────────
    const handleVisibilityChange = () => {
      if (document.hidden) {
        registerSecurityEvent('tab-switch', 'Browser tab switch detected');
      }
    };

    const handleBlur = () => {
      registerSecurityEvent('window-blur', 'Window lost focus');
    };

    // ── Fullscreen exit ────────────────────────────────────
    const handleFullscreenChange = () => {
      if (!document.fullscreenElement) {
        registerSecurityEvent('fullscreen-exit', 'Exited fullscreen mode');
        requestFullscreen();
      }
    };

    // ── Keyboard shortcuts ─────────────────────────────────
    const restrictedKeys = (e) => {
      // Allow Ctrl+C/V/X inside the code editor (textarea, input, Monaco)
      const tag = e.target?.tagName?.toLowerCase();
      const isEditable = tag === 'textarea' || tag === 'input'
        || e.target?.isContentEditable
        || e.target?.closest?.('.monaco-editor');

      const isClipboardKey = e.ctrlKey && ['c', 'v', 'x'].includes(e.key.toLowerCase());
      if (isEditable && isClipboardKey) return; // allow within editor

      const blocked =
        // Ctrl+C, Ctrl+V, Ctrl+X, Ctrl+P, Ctrl+S, Ctrl+U, Ctrl+Shift+I
        (e.ctrlKey && ['c', 'v', 'x', 'p', 's', 'u'].includes(e.key.toLowerCase())) ||
        (e.ctrlKey && e.shiftKey && ['i', 'j', 'c', 'k'].includes(e.key.toLowerCase())) ||
        // F12, F5
        ['F12', 'F5'].includes(e.key) ||
        // Alt+Tab cannot be prevented, but flag Alt usage
        (e.altKey && ['Tab', 'F4'].includes(e.key));

      if (blocked) {
        e.preventDefault();
        e.stopPropagation();
        registerSecurityEvent('keyboard', `Blocked key combo: ${e.ctrlKey ? 'Ctrl+' : ''}${e.shiftKey ? 'Shift+' : ''}${e.key}`);
      }
    };

    const handleStorage = (e) => {
      if (e.key !== tabLockStorageKey || !e.newValue) return;
      try {
        const parsed = JSON.parse(e.newValue);
        if (parsed?.tabId && parsed.tabId !== tabId) {
          registerSecurityEvent('multi-tab', 'Multiple tabs/windows detected');
        }
      } catch {
        // ignore malformed lock writes
      }
    };

    const detectDevtoolsOpen = () => {
      const widthGap = window.outerWidth - window.innerWidth;
      const heightGap = window.outerHeight - window.innerHeight;
      const likelyOpen = widthGap > 160 || heightGap > 160;
      if (likelyOpen) {
        registerSecurityEvent('devtools-open', 'Developer tools appear to be open');
      }
    };

    const devtoolsInterval = window.setInterval(detectDevtoolsOpen, 4000);

    const inspectCaptureDevices = async () => {
      if (!navigator.mediaDevices?.enumerateDevices) return;
      try {
        const devices = await navigator.mediaDevices.enumerateDevices();
        const suspicious = devices.some((d) => {
          const label = (d.label || '').toLowerCase();
          return d.kind === 'videoinput' && (
            label.includes('obs')
            || label.includes('xsplit')
            || label.includes('manycam')
            || label.includes('virtual camera')
            || label.includes('snap camera')
            || label.includes('vmix')
          );
        });

        if (suspicious) {
          registerSecurityEvent('recording-tool', 'Potential virtual camera / recording tool detected');
        }
      } catch {
        // device labels can be unavailable without permission; ignore
      }
    };

    inspectCaptureDevices();

    const onBeforeUnload = (e) => {
      e.preventDefault();
      e.returnValue = '';
      registerSecurityEvent('unload-attempt', 'Attempted to refresh/close the exam window');

      const sid = sessionIdRef.current;
      if (!sid) return;

      const endpoint = `/api/proctoring/sessions/${encodeURIComponent(sid)}/media-status`;
      const body = JSON.stringify({ reason: 'BROWSER_CLOSED' });
      if (navigator.sendBeacon) {
        const blob = new Blob([body], { type: 'application/json' });
        navigator.sendBeacon(endpoint, blob);
      } else {
        fetch(endpoint, {
          method: 'PATCH',
          headers: { 'Content-Type': 'application/json' },
          body,
          keepalive: true,
          credentials: 'include',
        }).catch(() => {});
      }
    };

    // ── Attach event listeners ─────────────────────────────
    document.addEventListener('copy', blockClipboard, true);
    document.addEventListener('cut', blockClipboard, true);
    document.addEventListener('paste', blockClipboard, true);
    document.addEventListener('contextmenu', blockContextMenu, true);
    document.addEventListener('visibilitychange', handleVisibilityChange);
    document.addEventListener('fullscreenchange', handleFullscreenChange);
    window.addEventListener('blur', handleBlur);
    document.addEventListener('keydown', restrictedKeys, true);
    window.addEventListener('storage', handleStorage);
    window.addEventListener('beforeunload', onBeforeUnload);
    window.addEventListener('mousemove', resetInactivityTimer, true);
    window.addEventListener('mousedown', resetInactivityTimer, true);
    window.addEventListener('keydown', resetInactivityTimer, true);
    window.addEventListener('touchstart', resetInactivityTimer, true);
    window.addEventListener('scroll', resetInactivityTimer, true);

    // Request fullscreen on mount
    requestFullscreen();

    return () => {
      document.removeEventListener('copy', blockClipboard, true);
      document.removeEventListener('cut', blockClipboard, true);
      document.removeEventListener('paste', blockClipboard, true);
      document.removeEventListener('contextmenu', blockContextMenu, true);
      document.removeEventListener('visibilitychange', handleVisibilityChange);
      document.removeEventListener('fullscreenchange', handleFullscreenChange);
      window.removeEventListener('blur', handleBlur);
      document.removeEventListener('keydown', restrictedKeys, true);
      window.removeEventListener('storage', handleStorage);
      window.removeEventListener('beforeunload', onBeforeUnload);
      window.removeEventListener('mousemove', resetInactivityTimer, true);
      window.removeEventListener('mousedown', resetInactivityTimer, true);
      window.removeEventListener('keydown', resetInactivityTimer, true);
      window.removeEventListener('touchstart', resetInactivityTimer, true);
      window.removeEventListener('scroll', resetInactivityTimer, true);
      window.clearInterval(heartbeat);
      window.clearInterval(devtoolsInterval);
      if (inactivityTimerRef.current) {
        window.clearTimeout(inactivityTimerRef.current);
        inactivityTimerRef.current = null;
      }
      const latestLock = localStorage.getItem(tabLockStorageKey);
      if (latestLock) {
        try {
          const parsed = JSON.parse(latestLock);
          if (parsed?.tabId === tabId) {
            localStorage.removeItem(tabLockStorageKey);
          }
        } catch {
          localStorage.removeItem(tabLockStorageKey);
        }
      }
      exitFullscreen();
    };
  }, [enabled, registerSecurityEvent, requestFullscreen, exitFullscreen, tabLockStorageKey]);

  return {
    requestFullscreen,
    exitFullscreen,
    violations,
    riskScore,
    warningCount,
    violationCount,
  };
}
>>>>>>> Stashed changes
