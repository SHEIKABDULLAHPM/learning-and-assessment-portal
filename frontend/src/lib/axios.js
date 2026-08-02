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

const shouldAttemptRefresh = (error) => {
  const status = error?.response?.status;
  // Only a 401 (expired/unauthenticated access token) is fixable by a token refresh.
  // A 403 means "authenticated but forbidden" and will never be resolved by refreshing.
  if (status !== 401) return false;

  const requestUrl = String(error?.config?.url || '');
  // Never recurse on auth endpoints themselves.
  if (requestUrl.includes('/auth/refresh') || requestUrl.includes('/auth/login') || requestUrl.includes('/auth/register') || requestUrl.includes('/auth/google')) {
    return false;
  }

  return !error?.config?._retry;
};

// Response interceptor for handling auth errors
api.interceptors.response.use(
  (response) => response,
  async (error) => {
    if (shouldAttemptRefresh(error)) {
      const originalRequest = error.config;
      originalRequest._retry = true;

      try {
        if (!refreshInFlight) {
          refreshInFlight = api.post('/auth/refresh');
        }
        await Promise.race([
          refreshInFlight,
          new Promise((_, reject) =>
            setTimeout(() => reject(new Error('refresh-timeout')), 15000),
          ),
        ]);
        return api(originalRequest);
      } catch (refreshError) {
        // Fall through to normalized auth error below.
        error = refreshError;
      } finally {
        refreshInFlight = null;
      }
    }

    if (error.response?.status === 401) {
      error.response.data = {
        message: error.response?.data?.message || error.response?.data?.error || 'Authentication failed. Please login again.',
      };
    }
    return Promise.reject(error);
  }
);

export default api;