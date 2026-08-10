import { useState, useEffect, useCallback } from 'react';
import api from '../../lib/axios';
import { queryClient } from '../../lib/queryClient';
import { AuthContext } from '../../hooks/useAuth';

/**
 * AuthProvider – fetches the current session from `/api/auth/me` (cookie-based)
 * and exposes user info + helpers to the whole app.
 */
export default function AuthProvider({ children }) {
  const [user, setUser] = useState(null);       // { email, role, userId }
  const [loading, setLoading] = useState(true);  // true until first /me call resolves

  /** Fetch the current session from the server */
  const refresh = useCallback(async () => {
    try {
      const res = await api.get('/auth/me');
      setUser(res.data);
    } catch (err) {
      // On expired access token, try one refresh cycle before clearing session.
      if (err?.response?.status === 401) {
        try {
          await api.post('/auth/refresh');
          const retried = await api.get('/auth/me');
          setUser(retried.data);
          return;
        } catch {
          // no-op; user will be cleared below
        }
      }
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

  return (
    <AuthContext.Provider value={{ user, loading, login, logout, refresh }}>
      {children}
    </AuthContext.Provider>
  );
}
