<<<<<<< Updated upstream
import { Link, useNavigate } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { Mail, Lock, ArrowRight, Loader2 } from 'lucide-react';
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
  const { login } = useAuth();
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(loginSchema),
  });

  const redirectByRole = (role) => {
    if (role === 'ADMIN') {
      navigate('/instructor/dashboard');
    } else if (role === 'INSTRUCTOR') {
      navigate('/instructor/dashboard');
    } else if (role === 'FACULTY') {
      navigate('/faculty/dashboard');
    } else {
      navigate('/student/dashboard');
    }
  };

  const onSubmit = async (data) => {
    try {
      const response = await api.post('/auth/login', {
        email: data.email,
        password: data.password
      });

      const { role, message, userId, authId } = response.data || {};
      login({ role, userId, email: data.email, authId });

      if (role) {
        toast.success(message || 'Welcome back!');
        redirectByRole(role);
      } else {
        toast.success('Welcome back!');
        navigate('/student/dashboard');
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

      if (role) {
        redirectByRole(role);
      } else {
        navigate('/student/dashboard');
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
          Or <Link to="/register" className="font-medium text-blue-600 hover:text-blue-500">create a new account</Link>
        </>
      }
    >
      <form className="space-y-6" onSubmit={handleSubmit(onSubmit)}>
        <div className="rounded-md border border-blue-100 bg-blue-50 px-3 py-2 text-xs text-blue-800">
          Faculty and instructor use separate portals:
          <div className="mt-1 flex gap-3">
            <Link to="/faculty/login" className="font-semibold underline">Faculty Login</Link>
            <Link to="/instructor/login" className="font-semibold underline">Instructor Login</Link>
          </div>
        </div>

        <Input
          label="Email address"
          type="email"
          icon={Mail}
          placeholder="student@example.com"
          error={errors.email}
          {...register('email')}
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
              className="h-4 w-4 text-blue-600 focus:ring-blue-500 border-gray-300 rounded"
            />
            <label htmlFor="remember-me" className="ml-2 block text-sm text-gray-900">
              Remember me
            </label>
          </div>
          <div className="text-sm">
            <a href="#" className="font-medium text-blue-600 hover:text-blue-500">
              Forgot your password?
            </a>
          </div>
        </div>

        <button
          type="submit"
          disabled={isSubmitting}
          className="w-full flex justify-center items-center py-2 px-4 border border-transparent rounded-md shadow-sm text-sm font-medium text-white bg-blue-600 hover:bg-blue-700 focus:outline-none focus:ring-2 focus:ring-offset-2 focus:ring-blue-500 disabled:opacity-50 disabled:cursor-not-allowed"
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
              onError={() => {
                toast.error('Google login failed');
              }}
              useOneTap={GOOGLE_ONE_TAP_ENABLED}
              width="300"
            />
          </div>
        )}
      </form>
    </AuthLayout>
  );
=======
import { Link, useNavigate } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { Mail, Lock, ArrowRight, Loader2 } from 'lucide-react';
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
  const { login } = useAuth();
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(loginSchema),
  });

  const redirectByRole = (role) => {
    if (role === 'ADMIN') {
      navigate('/instructor/dashboard');
    } else if (role === 'INSTRUCTOR') {
      navigate('/instructor/dashboard');
    } else if (role === 'FACULTY') {
      navigate('/faculty/dashboard');
    } else {
      navigate('/student/dashboard');
    }
  };

  const onSubmit = async (data) => {
    try {
      const response = await api.post('/auth/login', {
        email: data.email,
        password: data.password
      });

      const { role, message, userId, authId } = response.data || {};
      login({ role, userId, email: data.email, authId });

      if (role) {
        toast.success(message || 'Welcome back!');
        redirectByRole(role);
      } else {
        toast.success('Welcome back!');
        navigate('/student/dashboard');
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

      if (role) {
        redirectByRole(role);
      } else {
        navigate('/student/dashboard');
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
          Or <Link to="/register" className="font-medium text-blue-600 hover:text-blue-500">create a new account</Link>
        </>
      }
    >
      <form className="space-y-6" onSubmit={handleSubmit(onSubmit)}>
        <div className="rounded-md border border-blue-100 bg-blue-50 px-3 py-2 text-xs text-blue-800">
          Faculty and instructor use separate portals:
          <div className="mt-1 flex gap-3">
            <Link to="/faculty/login" className="font-semibold underline">Faculty Login</Link>
            <Link to="/instructor/login" className="font-semibold underline">Instructor Login</Link>
          </div>
        </div>

        <Input
          label="Email address"
          type="email"
          icon={Mail}
          placeholder="student@example.com"
          error={errors.email}
          {...register('email')}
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
              className="h-4 w-4 text-blue-600 focus:ring-blue-500 border-gray-300 rounded"
            />
            <label htmlFor="remember-me" className="ml-2 block text-sm text-gray-900">
              Remember me
            </label>
          </div>
          <div className="text-sm">
            <a href="#" className="font-medium text-blue-600 hover:text-blue-500">
              Forgot your password?
            </a>
          </div>
        </div>

        <button
          type="submit"
          disabled={isSubmitting}
          className="w-full flex justify-center items-center py-2 px-4 border border-transparent rounded-md shadow-sm text-sm font-medium text-white bg-blue-600 hover:bg-blue-700 focus:outline-none focus:ring-2 focus:ring-offset-2 focus:ring-blue-500 disabled:opacity-50 disabled:cursor-not-allowed"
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
              onError={() => {
                toast.error('Google login failed');
              }}
              useOneTap={GOOGLE_ONE_TAP_ENABLED}
              width="300"
            />
          </div>
        )}
      </form>
    </AuthLayout>
  );
>>>>>>> Stashed changes
}