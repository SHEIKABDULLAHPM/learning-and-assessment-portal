import { createContext, useContext } from 'react';

export const AuthContext = createContext(null);

/** Hook for consuming auth state */
export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within <AuthProvider>');
  return ctx;
}
