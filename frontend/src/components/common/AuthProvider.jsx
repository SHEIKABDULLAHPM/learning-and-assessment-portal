import { useState, useEffect, useCallback, useRef } from 'react';
import api, { setSessionActive, refreshSession, SESSION_EXPIRED_EVENT } from '../../lib/axios';
import { queryClient } from '../../lib/queryClient';
import { AuthContext } from '../../hooks/useAuth';

/**
 * Minutes of user inactivity before the client asks the server whether the
 * session is still alive. Must stay aligned with the server's
 * `jwt.session-idle-minutes` (60) — a shorter client window signs the user out
 * while the server still considers the session valid. Can be tuned with
 * `VITE_SESSION_IDLE_MINUTES`.
 */
const IDLE_MINUTES = Number(import.meta.env.VITE_SESSION_IDLE_MINUTES ?? 60);
const IDLE_TIMEOUT_MS =
  (Number.isFinite(IDLE_MINUTES) && IDLE_MINUTES > 0 ? IDLE_MINUTES : 60) * 60_000;
/** How often the idle clock is evaluated. */
const IDLE_TICK_MS = 30_000;
/** How often user activity is broadcast to other tabs (localStorage write). */
const ACTIVITY_PING_MS = 15_000;
const LAST_ACTIVITY_KEY = 'lap:last-activity';
/** While an assessment is running the idle timer must never fire. */
const PROCTORING_TOKEN_KEY = 'proctoring_session_token';
const ACTIVITY_EVENTS = ['mousemove', 'mousedown', 'keydown', 'wheel', 'scroll', 'touchstart', 'focus'];

const ACTIVITY_NOTICE =
  'You were signed out after a period of inactivity. Please sign in again.';
const EXPIRED_NOTICE = 'Your session has expired. Please sign in again.';
const SESSION_NOTICE_KEY = 'lap:session-notice';

/**
 * AuthProvider – fetches the current session from `/api/auth/me` (cookie-based)
 * and exposes user info + helpers to the whole app.
 *
 * It also owns session lifetime on the client:
 *  - an inactivity timer that signs the user out (skipped during an exam),
 *  - a listener for the app-wide "session expired" event raised by the axios
 *    interceptor when the server rejects a request and a refresh cannot help.
 */
export default function AuthProvider({ children }) {
  const [user, setUser] = useState(null);       // { email, role, userId }
  const [loading, setLoading] = useState(true);  // true until first /me call resolves
  const [sessionNotice, setSessionNotice] = useState(() => {
    try {
      const saved = sessionStorage.getItem(SESSION_NOTICE_KEY);
      if (saved) {
        sessionStorage.removeItem(SESSION_NOTICE_KEY);
        return saved;
      }
    } catch { /* ignore */ }
    return null;
  }); // shown once on the login page

  const lastActivityRef = useRef(Date.now());
  const lastPingRef = useRef(0);
  const endingRef = useRef(false);
  const probingRef = useRef(false);

  /** Fetch the current session from the server */
  const refresh = useCallback(async () => {
    try {
      const res = await api.get('/auth/me');
      setUser(res.data);
    } catch {
      // The axios interceptor already retries once through /auth/refresh and
      // re-runs the original request when the access token is expired but the
      // refresh token is still valid. By the time control lands here the refresh
      // cycle failed, so there is no valid session to restore.
      setUser(null);
      queryClient.clear(); // no valid session: drop any cached data from a prior user
    } finally {
      setLoading(false);
    }
  }, []);
  useEffect(() => {
    refresh();
  }, [refresh]);

  /** Call after a successful login / register – accepts the response data directly */
  const login = useCallback((userData) => {
    lastActivityRef.current = Date.now();
    setSessionNotice(null);
    setUser(userData);
  }, []);

  /** Logout – clears the cookie server-side, clears React Query cache, then resets local state */
  const logout = useCallback(async () => {
    try {
      await api.post('/auth/logout');
    } catch {
      // even if the call fails we clear client state
    }
    queryClient.clear(); // drop any cached pages/data belonging to the previous user
    // Drop any in-flight proctoring session data (signed exam token + session
    // payload) so it cannot be reused / uploaded after the user logs out.
    sessionStorage.removeItem("proctoring_session_token");
    sessionStorage.removeItem("proctoring_session");
    setUser(null);
  }, []);

  /** Sign out because the session ended, surfacing the reason on the login page. */
  const endSession = useCallback(async (notice) => {
    if (endingRef.current) return;
    endingRef.current = true;
    try {
      if (notice) {
        setSessionNotice(notice);
        try { sessionStorage.setItem(SESSION_NOTICE_KEY, notice); } catch { /* ignore */ }
      }
      await logout();
      const basePath = (import.meta.env.BASE_URL || '/assessment/').replace(/\/+$/, '');
      const normalizedPath = basePath && window.location.pathname.startsWith(basePath)
        ? (window.location.pathname.slice(basePath.length) || '/')
        : window.location.pathname;
      const publicPaths = ['/login', '/register', '/forgot-password', '/reset-password', '/unauthorized'];
      if (!publicPaths.some((p) => normalizedPath.startsWith(p))) {
        window.location.href = `${basePath}/login`;
      }
    } finally {
      endingRef.current = false;
    }
  }, [logout]);

  /** Let the axios layer know whether an active session exists. */
  useEffect(() => {
    setSessionActive(Boolean(user));
  }, [user]);

  /** Server-side session rejection (refresh token revoked / expired / idle). */
  useEffect(() => {
    if (!user) return undefined;
    const handleExpired = (event) => {
      endSession(event?.detail?.message || EXPIRED_NOTICE);
    };
    window.addEventListener(SESSION_EXPIRED_EVENT, handleExpired);
    return () => window.removeEventListener(SESSION_EXPIRED_EVENT, handleExpired);
  }, [user, endSession]);

  /**
   * Ask the server whether the session is still alive before signing the user
   * out. A frozen/suspended tab (laptop sleep, aggressive background throttling,
   * a clock jump) makes the local inactivity clock unreliable, so in those cases
   * only a server rejection ends the session. The probe never resurrects a
   * genuinely abandoned session: it can only renew an access token whose refresh
   * token is still inside the server's own idle window.
   */
  const probeSession = useCallback(async () => {
    if (probingRef.current) return;
    probingRef.current = true;
    try {
      let data;
      try {
        data = (await api.get('/auth/me'))?.data;
      } catch {
        // `/auth/*` calls are excluded from the axios auto-refresh, so renew the
        // access token explicitly here before re-reading the session.
        await refreshSession();
        data = (await api.get('/auth/me'))?.data;
      }
      if (data) setUser(data);
      // The server still accepts this session: restart the inactivity window.
      const now = Date.now();
      lastActivityRef.current = now;
      lastPingRef.current = now;
      try {
        localStorage.setItem(LAST_ACTIVITY_KEY, String(now));
      } catch {
        // storage unavailable – ignore
      }
    } catch {
      await endSession(ACTIVITY_NOTICE);
    } finally {
      probingRef.current = false;
    }
  }, [endSession]);

  /** Inactivity auto-logout, shared across tabs while no assessment is running. */
  useEffect(() => {
    if (!user) return undefined;

    lastActivityRef.current = Date.now();
    lastPingRef.current = 0;
    // Tracks when the idle clock last actually ran. A gap much larger than the
    // tick interval means the browser suspended/throttled timers (frozen tab,
    // sleeping laptop) or the system clock jumped — in that case the local idle
    // measurement cannot be trusted and the server is asked instead.
    let lastTick = Date.now();
    const wasSuspended = (now) => now - lastTick > IDLE_TICK_MS * 3;

    const noteActivity = () => {
      const now = Date.now();
      lastActivityRef.current = now;
      if (now - lastPingRef.current >= ACTIVITY_PING_MS) {
        lastPingRef.current = now;
        try {
          localStorage.setItem(LAST_ACTIVITY_KEY, String(now));
        } catch {
          // storage may be unavailable (private mode / quota) – ignore
        }
      }
    };

    const sharedLastActivity = () => {
      let last = lastActivityRef.current;
      try {
        const shared = Number(localStorage.getItem(LAST_ACTIVITY_KEY));
        if (Number.isFinite(shared) && shared > last) last = shared;
      } catch {
        // ignore storage read failures
      }
      return last;
    };

    const evaluateIdle = (suspended) => {
      if (Date.now() - sharedLastActivity() < IDLE_TIMEOUT_MS) return;
      if (suspended) {
        // Clock unreliable → let the server decide.
        probeSession();
      } else {
        endSession(ACTIVITY_NOTICE);
      }
    };

    const timer = window.setInterval(() => {
      const now = Date.now();
      const suspended = wasSuspended(now);
      lastTick = now;
      // An assessment in progress must never be interrupted by the idle timer.
      // The shared timestamp is refreshed too: the exam is active work, and a
      // stale value would otherwise trip the 60-minute rule the instant the exam
      // ended and the token was cleared.
      if (sessionStorage.getItem(PROCTORING_TOKEN_KEY)) {
        lastActivityRef.current = now;
        lastPingRef.current = now;
        try {
          localStorage.setItem(LAST_ACTIVITY_KEY, String(now));
        } catch { /* storage unavailable – ignore */ }
        return;
      }
      evaluateIdle(suspended);
    }, IDLE_TICK_MS);

    const handleVisibilityChange = () => {
      if (document.visibilityState !== 'visible') return;
      const now = Date.now();
      const suspended = wasSuspended(now);
      lastTick = now;
      if (sessionStorage.getItem(PROCTORING_TOKEN_KEY)) {
        lastActivityRef.current = Date.now();
        lastPingRef.current = Date.now();
        try {
          localStorage.setItem(LAST_ACTIVITY_KEY, String(Date.now()));
        } catch { /* storage unavailable – ignore */ }
        return;
      }
      evaluateIdle(suspended);
    };

    ACTIVITY_EVENTS.forEach((evt) => window.addEventListener(evt, noteActivity, { passive: true }));
    document.addEventListener('visibilitychange', handleVisibilityChange);
    return () => {
      window.clearInterval(timer);
      ACTIVITY_EVENTS.forEach((evt) => window.removeEventListener(evt, noteActivity));
      document.removeEventListener('visibilitychange', handleVisibilityChange);
    };
  }, [user, endSession, probeSession]);

  const clearSessionNotice = useCallback(() => setSessionNotice(null), []);

  return (
    <AuthContext.Provider value={{ user, loading, login, logout, refresh, sessionNotice, clearSessionNotice }}>
      {children}
    </AuthContext.Provider>
  );
}
