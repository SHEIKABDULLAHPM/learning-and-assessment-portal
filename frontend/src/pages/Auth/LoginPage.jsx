import { useEffect, useCallback } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { Mail, Lock, ArrowRight, Loader2, AlertCircle } from 'lucide-react';
import { loginSchema } from '../../features/auth/schemas';
import AuthLayout from '../../features/auth/AuthLayout';
import Input from '../../components/ui/Input';
import toast from 'react-hot-toast';
import api from '../../lib/axios';
import { GoogleLogin } from '@react-oauth/google';
import { useAuth } from '../../hooks/useAuth';

const GOOGLE_CLIENT_ID = import.meta.env.VITE_GOOGLE_CLIENT_ID;
const GOOGLE_LOGIN_FLAG = String(import.meta.env.VITE_ENABLE_GOOGLE_LOGIN ?? '').trim().toLowerCase();
const GOOGLE_LOGIN_ENABLED = Boolean(GOOGLE_CLIENT_ID) && GOOGLE_LOGIN_FLAG !== 'false';
const GOOGLE_ONE_TAP_ENABLED = String(import.meta.env.VITE_GOOGLE_ONE_TAP || '').toLowerCase() === 'true';

export default function LoginPage() {
  const navigate = useNavigate();
  const { user, login, sessionNotice, clearSessionNotice } = useAuth();
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(loginSchema),
  });

  const redirectByRole = useCallback(async (role) => {
    if (role === 'ADMIN') {
      navigate('/admin/dashboard');
    } else if (role === 'INSTRUCTOR') {
      navigate('/instructor/dashboard');
    } else {
      try {
        const res = await api.get('/proctoring/sessions/my-exit-redirect').then(r => r.data);
        if (res?.shouldRedirectToLearn && res?.courseId) {
          toast('Previous assessment session was closed. Instructor approval is required to reattempt.');
          navigate(`/student/my-courses/${res.courseId}/learn`, { replace: true });
          return;
        }
      } catch { /* fallback to default student landing */ }
      navigate('/student/courses');
    }
  }, [navigate]);

  useEffect(() => {
    if (user?.role) {
      redirectByRole(user.role);
    }
  }, [user, redirectByRole]);

  const onSubmit = async (data) => {
    try {
      const response = await api.post('/auth/login', {
        identifier: data.identifier,
        password: data.password
      });

      const { role, message, userId, authId } = response.data || {};
      login({ role, userId, email: data.identifier, authId });
      clearSessionNotice();

      if (role) {
        toast.success(message || 'Welcome back!');
        redirectByRole(role);
      } else {
        toast.success('Welcome back!');
        navigate('/student/courses');
      }
    } catch (error) {
      const apiMessage = error.response?.data?.message || 'Invalid credentials';
      toast.error(apiMessage);
    }
  };

  const handleGoogleSuccess = async (credentialResponse) => {
    try {
      const res = await api.post('/auth/google', {
        token: credentialResponse.credential
      });

      const { role, userId, authId, message } = res.data || {};
      login({ role, userId, authId });
      clearSessionNotice();

      if (role) {
        redirectByRole(role);
      } else {
        navigate('/student/courses');
      }
      toast.success(message || 'Google Login Successful!');
      
    } catch (error) {
      toast.error('Google authentication failed' + (error.response?.data?.message ? `: ${error.response.data.message}` : ''));
    }
  };

  return (
    <AuthLayout 
      title="Sign in to your account" 
      subtitle={
        <>
          Or <Link to="/register" className="font-medium text-indigo-600 hover:text-indigo-500">create a new account</Link>
        </>
      }
    >
      <form className="space-y-6" onSubmit={handleSubmit(onSubmit)}>
        {sessionNotice && (
          <div
            role="alert"
            className="flex items-start gap-3 rounded-lg border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800"
          >
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-amber-500" aria-hidden="true" />
            <p>{sessionNotice}</p>
          </div>
        )}

        <Input
          label="Username or Email"
          type="text"
          autoComplete="username"
          icon={Mail}
          placeholder="you@example.com or INSTRUCTOR3"
          error={errors.identifier}
          {...register('identifier')}
        />

        <Input
          label="Password"
          type="password"
          icon={Lock}
          placeholder="••••••••"
          error={errors.password}
          {...register('password')}
        />

        <div className="flex items-center justify-between">
          <div className="flex items-center">
            <input
              id="remember-me"
              type="checkbox"
              className="h-4 w-4 text-indigo-600 focus:ring-indigo-500 border-gray-300 rounded"
            />
            <label htmlFor="remember-me" className="ml-2 block text-sm text-gray-900">
              Remember me
            </label>
          </div>
          <div className="text-sm">
            <Link to="/forgot-password" className="font-medium text-indigo-600 hover:text-indigo-500">
              Forgot your password?
            </Link>
          </div>
        </div>

        <button
          type="submit"
          disabled={isSubmitting}
          className="w-full flex justify-center items-center py-2 px-4 border border-transparent rounded-md shadow-sm text-sm font-medium text-white bg-indigo-600 hover:bg-indigo-700 focus:outline-none focus:ring-2 focus:ring-offset-2 focus:ring-indigo-500 disabled:opacity-50 disabled:cursor-not-allowed"
        >
          {isSubmitting ? (
            <>
              <Loader2 className="animate-spin -ml-1 mr-2 h-4 w-4" />
              Signing in...
            </>
          ) : (
            <>
              Sign in
              <ArrowRight className="ml-2 h-4 w-4" />
            </>
          )}
        </button>

        <div className="relative">
          <div className="absolute inset-0 flex items-center">
            <div className="w-full border-t border-gray-300" />
          </div>
          <div className="relative flex justify-center text-sm">
            <span className="px-2 bg-white text-gray-500">Or continue with</span>
          </div>
        </div>

        {GOOGLE_LOGIN_ENABLED && GOOGLE_CLIENT_ID && (
          <div className="mt-6 flex justify-center">
            <GoogleLogin
              onSuccess={handleGoogleSuccess}
              onError={(error) => {
                console.error('Google Sign-In failed to initialize:', error);
                toast.error('Google login failed to load. Check that the Google OAuth Client ID is configured and this site\'s origin is authorized in Google Cloud Console.');
              }}
              useOneTap={GOOGLE_ONE_TAP_ENABLED}
              width="300"
            />
          </div>
        )}
      </form>
    </AuthLayout>
  );
}