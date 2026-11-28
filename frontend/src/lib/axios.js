import axios from 'axios';

const configuredApiBaseUrl = import.meta.env.VITE_API_BASE_URL;
// Default to same-origin API so LAN IP access works without extra env config.
const apiBaseUrl = configuredApiBaseUrl || '/assessment/api';

const api = axios.create({
  baseURL: apiBaseUrl,
  withCredentials: true,           // send cookies with every request
  timeout: 40000
});

let refreshInFlight = null;

/** App-wide event fired when the server rejects a request with 401 and the
 *  session cannot be recovered by a refresh. AuthProvider listens for it and
 *  signs the user out, so a dead session never leaves a half-broken UI. */
export const SESSION_EXPIRED_EVENT = 'lap:session-expired';

/** True only while the app believes a user is signed in. Without this the very
 *  first `/auth/me` of an anonymous visitor (which legitimately 401s) would be
 *  reported as an expired session. */
let sessionActive = false;

/** Called by AuthProvider whenever the signed-in state changes. */
export const setSessionActive = (active) => {
  sessionActive = Boolean(active);
};

const isAuthEndpoint = (url) => String(url || '').includes('/auth/');

/**
 * Run (or join) a single in-flight access-token refresh.
 *
 * Callers that cannot rely on the response interceptor — notably the idle
 * probe, because `/auth/*` calls are deliberately excluded from the automatic
 * refresh — use this to renew an expired access token exactly once. The promise
 * owns its own cleanup, so concurrent callers share one request and the slot is
 * released as soon as it settles (success or failure).
 */
export const refreshSession = () => {
  if (!refreshInFlight) {
    refreshInFlight = api.post('/auth/refresh').finally(() => {
      refreshInFlight = null;
    });
  }
  return refreshInFlight;
};

const shouldAttemptRefresh = (error) => {
  const status = error?.response?.status;
  // Only a 401 (expired/unauthenticated access token) is fixable by a token refresh.
  // A 403 means "authenticated but forbidden" and will never be resolved by refreshing.
  if (status !== 401) return false;

  // Never recurse on auth endpoints themselves.
  if (isAuthEndpoint(error?.config?.url)) return false;

  return !error?.config?._retry;
};

const emitSessionExpired = (message) => {
  if (typeof window === 'undefined') return;
  window.dispatchEvent(new CustomEvent(SESSION_EXPIRED_EVENT, { detail: { message } }));
};

// Response interceptor for handling auth errors
api.interceptors.response.use(
  (response) => response,
  async (error) => {
    let refreshFailed = false;

    if (shouldAttemptRefresh(error)) {
      const originalRequest = error.config;
      originalRequest._retry = true;

      try {
        await Promise.race([
          refreshSession(),
          new Promise((_, reject) =>
            setTimeout(() => reject(new Error('refresh-timeout')), 15000),
          ),
        ]);
        return api(originalRequest);
      } catch (refreshError) {
        // Fall through to normalized auth error below.
        refreshFailed = true;
        error = refreshError;
      }
    }

    // A refresh that failed for a TRANSIENT reason (network error, the 15s
    // refresh timeout, a 5xx from a restarting backend node) must never end an
    // otherwise-live session: the next request simply retries the refresh. Only
    // an explicit auth rejection from /auth/refresh is a real session end.
    const refreshStatus = refreshFailed ? error?.response?.status : undefined;
    const refreshAuthRejected =
      refreshFailed && (refreshStatus === 401 || refreshStatus === 403);
    const originalUnauthorized = !refreshFailed && error.response?.status === 401;

    if (originalUnauthorized || refreshAuthRejected) {
      const requestUrl = String(error?.config?.url || '');
      // A 401 from a business endpoint while a session was open means the
      // session is over: either the refresh token itself was rejected
      // (revoked / expired / idle) or the endpoint is not refreshable. Either
      // way AuthProvider must sign the user out so the UI cannot get stuck
      // showing a logged-in shell with every request failing.
      // Plain `/auth/*` calls are excluded when no refresh was attempted,
      // because they are how the app learns nobody is signed in (mount-time
      // `/auth/me`, logout, login retry).
      const expectedAnonymousCall = !refreshFailed && isAuthEndpoint(requestUrl);
      if (sessionActive && !expectedAnonymousCall) {
        emitSessionExpired(
          error.response?.data?.message
            || 'Your session has expired. Please sign in again.',
        );
      }
      if (error.response) {
        error.response.data = {
          message: error.response?.data?.message || error.response?.data?.error || 'Authentication failed. Please login again.',
        };
      }
    }
    return Promise.reject(error);
  }
);

export default api;
