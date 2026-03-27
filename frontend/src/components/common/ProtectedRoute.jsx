import { Navigate, Outlet } from 'react-router-dom';
import { useAuth } from '../../hooks/useAuth';
import LoadingSpinner from './LoadingSpinner';

/**
 * ProtectedRoute – guards routes based on authentication and role.
 *
 * @param {string|string[]} allowedRoles – role(s) that may access the child routes
 * @param {React.ReactNode}  children     – optional inline element (falls back to <Outlet />)
 */
export default function ProtectedRoute({ allowedRoles, children }) {
  const { user, loading } = useAuth();

  // Still checking the session cookie
  if (loading) return <LoadingSpinner />;

  // Not logged in → send to login
  if (!user) {
    return <Navigate to="/login" replace />;
  }

  // Normalise to an array so callers can pass a single string or an array
  const roles = Array.isArray(allowedRoles) ? allowedRoles : [allowedRoles];

  // Logged in but wrong role → redirect to their own dashboard
  if (!roles.includes(user.role)) {
    const home = user.role === 'INSTRUCTOR'
      ? '/instructor/dashboard'
      : user.role === 'ADMIN'
        ? '/instructor/dashboard'
      : user.role === 'FACULTY'
        ? '/faculty/dashboard'
        : '/student/dashboard';
    return <Navigate to={home} replace />;
  }

  // Authorised
  return children ?? <Outlet />;
}
