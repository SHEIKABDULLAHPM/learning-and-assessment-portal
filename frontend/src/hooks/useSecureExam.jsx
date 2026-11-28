import { useEffect, useRef, useCallback, useState, useMemo } from 'react';
import { reportViolation } from '../features/proctoring/proctoringService';
import useKeyboardControl from './useKeyboardControl';

const RISK_TERMINATION_THRESHOLD = 100;
const EVENT_COOLDOWN_MS = 1200;
// DevTools detection: the classic outerWidth/innerWidth heuristic. A 160px
// threshold is a false-positive machine — browser chrome (tab strip + bookmarks
// bar + OS title bar), the find bar, and display zoom all produce gaps over
// 160px, and the old code reported a NEW violation every 4s while the gap
// persisted (24 risk each) — a student whose window merely had a large chrome
// gap hit risk 100 and was auto-terminated ~20s into the exam. Only a genuinely
// docked DevTools panel produces a gap >= 300px, and the detection below now
// (1) requires two consecutive above-threshold samples so transient exam-start
// resizes (fullscreen transition, permission prompts) never count, and
// (2) is edge-triggered — reported once per occurrence, never re-accumulated
// every 4s while it stays open.
const DEVTOOLS_GAP_THRESHOLD = 300;
const DEVTOOLS_CONFIRMATION_SAMPLES = 2;
const TAB_SWITCH_TERMINATION_COUNT = 2;
const INACTIVITY_TIMEOUT_MS = 120000;

const SECURITY_EVENT_CONFIG = {
  'tab-switch': { category: 'violation', severity: 'MEDIUM', riskDelta: 14, pattern: 'focus-loss' },
  'window-blur': { category: 'warning', severity: 'LOW', riskDelta: 8, pattern: 'focus-loss' },
  'fullscreen-exit': { category: 'warning', severity: 'LOW', riskDelta: 10, pattern: 'fullscreen' },
  'multi-tab': { category: 'violation', severity: 'HIGH', riskDelta: 28, pattern: 'multi-tab' },
  'devtools-open': { category: 'violation', severity: 'MEDIUM', riskDelta: 24, pattern: 'devtools' },
  devtools: { category: 'warning', severity: 'LOW', riskDelta: 10, pattern: 'devtools' },
  clipboard: { category: 'control', severity: 'LOW', riskDelta: 0, pattern: 'clipboard' },
  contextmenu: { category: 'control', severity: 'LOW', riskDelta: 0, pattern: 'right-click' },
  keyboard: { category: 'control', severity: 'LOW', riskDelta: 0, pattern: 'restricted-keys' },
  'text-selection': { category: 'control', severity: 'LOW', riskDelta: 0, pattern: 'text-selection' },
  'drag-drop': { category: 'violation', severity: 'HIGH', riskDelta: 22, pattern: 'external-content-drop' },
  'recording-tool': { category: 'violation', severity: 'HIGH', riskDelta: 20, pattern: 'capture-device' },
  'unload-attempt': { category: 'violation', severity: 'MEDIUM', riskDelta: 12, pattern: 'exit-attempt' },
  // Quiet reading between questions is expected — the backend's heartbeat
  // inactivity sweep is authoritative for genuine inactivity violations, so the
  // client-side detector reports it as a warning without adding risk (it
  // previously fell into the generic fallback: violation/MEDIUM/+8 every time).
  'inactivity-timeout': { category: 'warning', severity: 'MEDIUM', riskDelta: 0, pattern: 'inactivity' },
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
 *  - Copy/paste/cut controls (configurable)
 *  - Right-click control (configurable)
 *  - Tab-switching / visibility-change detection
 *  - Keyboard-shortcut blocking (configurable)
 *  - Question text-selection control (configurable)
 *  - Fullscreen-exit detection
 *  - Reports violations to backend when sessionId is provided
 *
 * @param {Object}   options
 * @param {boolean}  options.enabled   – whether security is active
 * @param {function} options.onViolation – callback with { type, message } on breach
 * @param {function} options.onWarning – callback with warning guidance payload
 * @param {function} options.onRiskUpdate – callback with cumulative risk snapshot
 * @param {string}   options.sessionId  – proctoring session ID for backend reporting
 * @param {string}   options.sessionToken – signed session token required for backend violation reporting
 * @param {string|number} options.assessmentId – assessment id for single-tab exam lock
 * @returns {{ requestFullscreen, exitFullscreen, violations, riskScore, warningCount, violationCount }}
 */
export default function useSecureExam({
  enabled = true,
  policy,
  onViolation,
  onWarning,
  onRiskUpdate,
  sessionId,
  sessionToken,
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
  const warningThresholdNotifiedRef = useRef(false);
  const devtoolsCandidateCountRef = useRef(0);
  const devtoolsOpenActiveRef = useRef(false);

  const effectivePolicy = useMemo(
    () => ({
      tabSwitchDetectionEnabled: true,
      multiTabDetectionEnabled: true,
      tabSwitchLimit: TAB_SWITCH_TERMINATION_COUNT,
      copyPasteAllowed: false,
      pasteInAnswersAllowed: false,
      fullscreenRequired: true,
      clipboardMonitoring: true,
      rightClickDisabled: true,
      keyboardBlockingEnabled: true,
      textSelectionDisabled: true,
      warningThreshold: 3,
      autoTerminate: true,
      maxViolationLimit: 5,
      ...(policy || {}),
    }),
    [policy]
  );

  const sessionIdRef = useRef(sessionId);
  const sessionTokenRef = useRef(sessionToken);

  useEffect(() => {
    sessionIdRef.current = sessionId;
  }, [sessionId]);
  useEffect(() => {
    sessionTokenRef.current = sessionToken;
  }, [sessionToken]);

  const assessmentKey = assessmentId != null ? String(assessmentId) : 'global';
  const tabLockStorageKey = `secure-exam-lock:${assessmentKey}`;

  const registerSecurityEvent = useCallback((type, message, context = {}, options = {}) => {
    if (terminatedRef.current) {
      return;
    }

    const { forceTrack = false } = options;

    const key = String(type || '').trim().toLowerCase();
    const cooldownSuffix = context?.cooldownKey ? `:${String(context.cooldownKey).trim().toLowerCase()}` : '';
    const cooldownKey = `${key}${cooldownSuffix}`;
    const now = Date.now();
    const lastAt = eventCooldownRef.current[cooldownKey] || 0;
    if (now - lastAt < EVENT_COOLDOWN_MS) {
      return;
    }
    eventCooldownRef.current[cooldownKey] = now;

    const config = getEventConfig(type);
    if ((key === 'tab-switch' || key === 'window-blur') && !effectivePolicy.tabSwitchDetectionEnabled) {
      return;
    }
    if (key === 'multi-tab' && !effectivePolicy.multiTabDetectionEnabled) {
      return;
    }
    if (key === 'fullscreen-exit' && !effectivePolicy.fullscreenRequired) {
      return;
    }
    if (key === 'contextmenu' && !effectivePolicy.rightClickDisabled && !forceTrack) {
      return;
    }
    if (key === 'keyboard' && !effectivePolicy.keyboardBlockingEnabled && !forceTrack) {
      return;
    }

    if (key === 'clipboard' && !effectivePolicy.clipboardMonitoring && !forceTrack) {
      return;
    }

    const isControlEvent = config.category === 'control';
    const appliedRiskDelta = isControlEvent ? 0 : config.riskDelta;
    const nextRisk = isControlEvent
      ? riskScoreRef.current
      : Math.min(RISK_TERMINATION_THRESHOLD, riskScoreRef.current + appliedRiskDelta);

    if (!isControlEvent) {
      riskScoreRef.current = nextRisk;
      setRiskScore(nextRisk);
    }

    if (!isControlEvent) {
      if (config.category === 'warning') {
        warningCountRef.current += 1;
        setWarningCount(warningCountRef.current);
      } else {
        violationCountRef.current += 1;
        setViolationCount(violationCountRef.current);
      }
    }

    const payload = {
      type: key,
      category: config.category,
      severity: config.severity,
      riskDelta: appliedRiskDelta,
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

    if (!isControlEvent) {
      if (config.category === 'warning') {
        onWarning?.(payload);
      } else {
        onViolation?.(payload);
      }
      onRiskUpdate?.(payload);
    }

    if (sessionIdRef.current && sessionTokenRef.current && (!isControlEvent || forceTrack)) {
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
      }, sessionTokenRef.current).catch(() => {});
    }

    const tabSwitchLimit = Math.max(1, Number(effectivePolicy.tabSwitchLimit || TAB_SWITCH_TERMINATION_COUNT));
    if (key === 'tab-switch' && tabSwitchCountRef.current >= tabSwitchLimit && effectivePolicy.autoTerminate) {
      onWarning?.({
        type: 'termination-threshold-reached',
        policyReason: 'TAB_SWITCH_LIMIT_REACHED',
        message: 'Tab-switch limit reached. Backend policy enforcement is evaluating this session.',
        tabSwitchCount: tabSwitchCountRef.current,
      });
      return;
    }

    if (!warningThresholdNotifiedRef.current && warningCountRef.current >= Math.max(1, Number(effectivePolicy.warningThreshold || 3))) {
      warningThresholdNotifiedRef.current = true;
      onWarning?.({
        type: 'warning-threshold',
        message: `Warning threshold reached (${warningCountRef.current}).`,
        warningCount: warningCountRef.current,
        riskScore: nextRisk,
      });
    }

    if (effectivePolicy.autoTerminate && violationCountRef.current >= Math.max(1, Number(effectivePolicy.maxViolationLimit || 5))) {
      onWarning?.({
        type: 'termination-threshold-reached',
        policyReason: 'POLICY_MAX_VIOLATIONS_REACHED',
        message: 'Violation limit reached. Backend policy enforcement is evaluating this session.',
        violationCount: violationCountRef.current,
      });
      return;
    }

    if (effectivePolicy.autoTerminate && nextRisk >= RISK_TERMINATION_THRESHOLD) {
      onWarning?.({
        type: 'termination-threshold-reached',
        policyReason: 'RISK_THRESHOLD_REACHED',
        message: 'Risk threshold reached. Backend policy enforcement is evaluating this session.',
        riskScore: nextRisk,
      });
    }
  }, [effectivePolicy.autoTerminate, effectivePolicy.clipboardMonitoring, effectivePolicy.fullscreenRequired, effectivePolicy.keyboardBlockingEnabled, effectivePolicy.maxViolationLimit, effectivePolicy.multiTabDetectionEnabled, effectivePolicy.rightClickDisabled, effectivePolicy.tabSwitchDetectionEnabled, effectivePolicy.tabSwitchLimit, effectivePolicy.warningThreshold, onViolation, onWarning, onRiskUpdate]);

  const handleKeyboardSecurityEvent = useCallback((event) => {
    if (!event) {
      return;
    }

    registerSecurityEvent(
      event.type || 'keyboard',
      event.message || 'Suspicious keyboard/clipboard interaction detected',
      event.context || {},
      { forceTrack: true }
    );
  }, [registerSecurityEvent]);

  useKeyboardControl({
    enabled,
    keyboardBlockingEnabled: effectivePolicy.keyboardBlockingEnabled,
    clipboardBlockingEnabled: !effectivePolicy.copyPasteAllowed && !effectivePolicy.pasteInAnswersAllowed,
    copyPasteAllowed: effectivePolicy.copyPasteAllowed,
    pasteInAnswersAllowed: effectivePolicy.pasteInAnswersAllowed,
    onSecurityEvent: handleKeyboardSecurityEvent,
  });

  // ── Fullscreen helpers ──────────────────────────────────────
  const requestFullscreen = useCallback(() => {
    const el = document.documentElement;
    const rfs =
      el.requestFullscreen ||
      el.webkitRequestFullscreen ||
      el.msRequestFullscreen;

    if (!rfs) {
      return;
    }

    const maybePromise = rfs.call(el);
    if (maybePromise && typeof maybePromise.catch === 'function') {
      maybePromise.catch(() => {});
    }
  }, []);

  const exitFullscreen = useCallback(() => {
    const efs =
      document.exitFullscreen ||
      document.webkitExitFullscreen ||
      document.msExitFullscreen;
    if (!efs || !document.fullscreenElement) {
      return;
    }

    const maybePromise = efs.call(document);
    if (maybePromise && typeof maybePromise.catch === 'function') {
      maybePromise.catch(() => {});
    }
  }, []);

  useEffect(() => {
    if (!enabled) return;

    if (!tabLockIdRef.current) {
      // Same-tab reloads (F5) must keep the same tab identity — sessionStorage is
      // per-tab and survives reloads, while a genuinely new tab starts empty.
      // Without this, every refresh minted a new tabId, the previous lock still
      // looked fresh, and the reload was flagged as a second tab (+28 HIGH).
      try {
        tabLockIdRef.current = sessionStorage.getItem(`${tabLockStorageKey}:tabid`);
      } catch { /* storage unavailable */ }
    }
    if (!tabLockIdRef.current) {
      tabLockIdRef.current = globalThis.crypto?.randomUUID?.()
        || `tab-${Date.now()}-${Math.random().toString(36).slice(2)}`;
      try {
        sessionStorage.setItem(`${tabLockStorageKey}:tabid`, tabLockIdRef.current);
      } catch { /* storage unavailable */ }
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

    // ── Right-click ────────────────────────────────────────
    const blockContextMenu = (e) => {
      const blocked = effectivePolicy.rightClickDisabled;
      if (blocked) {
        e.preventDefault();
      }

      registerSecurityEvent(
        'contextmenu',
        blocked ? 'Right-click blocked by policy' : 'Right-click attempted',
        {
          blocked,
          targetTag: e.target?.tagName,
          cooldownKey: blocked ? 'blocked' : 'attempt',
        },
        { forceTrack: true }
      );
    };

    const blockTextSelection = (e) => {
      if (!effectivePolicy.textSelectionDisabled) {
        return;
      }
      const inQuestionArea = !!e.target?.closest?.('[data-question-content]');
      if (!inQuestionArea) {
        return;
      }
      e.preventDefault();

      registerSecurityEvent(
        'text-selection',
        'Question text selection blocked by policy',
        {
          blocked: true,
          inQuestionArea,
          cooldownKey: 'blocked',
        },
        { forceTrack: true }
      );
    };

    const blockDragDrop = (e) => {
      e.preventDefault();
      e.stopPropagation();

      registerSecurityEvent(
        'drag-drop',
        'External drag/drop content blocked during secure assessment',
        {
          blocked: true,
          targetTag: e.target?.tagName,
          cooldownKey: e.type,
        },
        { forceTrack: true }
      );
    };

    // ── Tab / visibility change ────────────────────────────
    const handleVisibilityChange = () => {
      if (!effectivePolicy.tabSwitchDetectionEnabled) return;
      if (document.hidden) {
        registerSecurityEvent('tab-switch', 'Browser tab switch detected');
      }
    };

    const handleBlur = () => {
      if (!effectivePolicy.tabSwitchDetectionEnabled) return;
      registerSecurityEvent('window-blur', 'Window lost focus');
    };

    // ── Fullscreen exit ────────────────────────────────────
    const handleFullscreenChange = () => {
      if (!effectivePolicy.fullscreenRequired) return;
      if (!document.fullscreenElement) {
        registerSecurityEvent('fullscreen-exit', 'Exited fullscreen mode');
        requestFullscreen();
      }
    };

    const handleStorage = (e) => {
      if (e.key !== tabLockStorageKey || !e.newValue) return;
      if (!effectivePolicy.multiTabDetectionEnabled) return;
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
      let likelyOpen = widthGap > DEVTOOLS_GAP_THRESHOLD || heightGap > DEVTOOLS_GAP_THRESHOLD;

      // Secondary check for undocked / standalone window DevTools via debugger execution timing
      if (!likelyOpen) {
        try {
          const t0 = performance.now();
          const check = new Function('debugger');
          check();
          if (performance.now() - t0 > 100) {
            likelyOpen = true;
          }
        } catch {
          // Function constructor restricted by environment / CSP
        }
      }

      if (!likelyOpen) {
        // Gap back to normal — reset both the confirmation counter and the
        // edge latch so a genuine re-open later is reported again.
        devtoolsCandidateCountRef.current = 0;
        devtoolsOpenActiveRef.current = false;
        return;
      }

      // Require consecutive above-threshold samples (default 2 x 4s) so a
      // transient window resize during the exam-start fullscreen transition or
      // a browser permission prompt can never register a violation.
      devtoolsCandidateCountRef.current += 1;
      if (devtoolsCandidateCountRef.current < DEVTOOLS_CONFIRMATION_SAMPLES) {
        return;
      }

      // Edge-triggered: report ONCE per occurrence. While DevTools stays open
      // the counter keeps ticking but no further violations are registered, so
      // risk never compounds to the 100 termination threshold from this signal
      // alone.
      if (devtoolsOpenActiveRef.current) {
        return;
      }
      devtoolsOpenActiveRef.current = true;
      registerSecurityEvent('devtools-open', 'Developer tools appear to be open');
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
    };

    // pagehide fires only when the tab/browser is actually unloading (never when
    // the user clicks Cancel on the beforeunload dialog). Terminate the active
    // session immediately with BROWSER_CLOSED and clear local session tokens so
    // the student cannot auto-resume without explicit instructor approval.
    let exitSent = false;
    const onPageHide = () => {
      const currentSessionId = sessionIdRef.current;
      if (exitSent || !currentSessionId) return;
      exitSent = true;
      try {
        sessionStorage.removeItem('proctoring_session');
        sessionStorage.removeItem('proctoring_session_token');
      } catch { /* ignore */ }
      try {
        fetch(`/assessment/api/proctoring/sessions/${encodeURIComponent(currentSessionId)}/end`, {
          method: 'POST',
          keepalive: true,
          credentials: 'include',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ reason: 'BROWSER_CLOSED' }),
        }).catch(() => {});
      } catch { /* ignore */ }
    };

    // ── Attach event listeners ─────────────────────────────
    document.addEventListener('selectstart', blockTextSelection, true);
    document.addEventListener('contextmenu', blockContextMenu, true);
    document.addEventListener('dragover', blockDragDrop, true);
    document.addEventListener('drop', blockDragDrop, true);
    document.addEventListener('visibilitychange', handleVisibilityChange);
    document.addEventListener('fullscreenchange', handleFullscreenChange);
    window.addEventListener('blur', handleBlur);
    window.addEventListener('storage', handleStorage);
    window.addEventListener('beforeunload', onBeforeUnload);
    window.addEventListener('pagehide', onPageHide);
    window.addEventListener('mousemove', resetInactivityTimer, true);
    window.addEventListener('mousedown', resetInactivityTimer, true);
    window.addEventListener('keydown', resetInactivityTimer, true);
    window.addEventListener('touchstart', resetInactivityTimer, true);
    window.addEventListener('scroll', resetInactivityTimer, true);

    // Request fullscreen on mount
    if (effectivePolicy.fullscreenRequired) {
      requestFullscreen();
    }

    return () => {
      document.removeEventListener('selectstart', blockTextSelection, true);
      document.removeEventListener('contextmenu', blockContextMenu, true);
      document.removeEventListener('dragover', blockDragDrop, true);
      document.removeEventListener('drop', blockDragDrop, true);
      document.removeEventListener('visibilitychange', handleVisibilityChange);
      document.removeEventListener('fullscreenchange', handleFullscreenChange);
      window.removeEventListener('blur', handleBlur);
      window.removeEventListener('storage', handleStorage);
      window.removeEventListener('beforeunload', onBeforeUnload);
      window.removeEventListener('pagehide', onPageHide);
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
      if (effectivePolicy.fullscreenRequired) {
        exitFullscreen();
      }
    };
  }, [effectivePolicy.fullscreenRequired, effectivePolicy.multiTabDetectionEnabled, effectivePolicy.rightClickDisabled, effectivePolicy.tabSwitchDetectionEnabled, effectivePolicy.textSelectionDisabled, enabled, registerSecurityEvent, requestFullscreen, exitFullscreen, tabLockStorageKey]);

  // ── Restore helpers for media interruptions ────────────────
  const restoreFullscreen = useCallback(() => {
    const el = document.documentElement;
    const rfs =
      el.requestFullscreen ||
      el.webkitRequestFullscreen ||
      el.msRequestFullscreen;

    if (!rfs) {
      return false;
    }

    const maybePromise = rfs.call(el);
    if (maybePromise && typeof maybePromise.catch === 'function') {
      maybePromise.catch(() => {});
    }
    return true;
  }, []);

  return {
    requestFullscreen,
    exitFullscreen,
    restoreFullscreen,
    violations,
    riskScore,
    warningCount,
    violationCount,
  };
}
