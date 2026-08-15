import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { Lock, Loader2, ArrowLeft, AlertCircle, ShieldCheck } from 'lucide-react';
import { resetPasswordSchema } from '../../features/auth/schemas';
import AuthLayout from '../../features/auth/AuthLayout';
import Input from '../../components/ui/Input';
import toast from 'react-hot-toast';
import api from '../../lib/axios';

/**
 * Reset Password — reached via the single-use, time-limited email reset link
 * (POST /auth/forgot-password → emailed link → this page). The token is read
 * from the URL query string and consumed on a successful reset.
 */
export default function ResetPasswordPage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const token = searchParams.get('token') || '';

  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState('');

  const resetForm = useForm({ resolver: zodResolver(resetPasswordSchema) });
  const { handleSubmit: resetSubmit } = resetForm;

  useEffect(() => {
    if (!token) {
      setErrorMessage('This reset link is invalid or incomplete. Please request a new one.');
    }
  }, [token]);

  const onSubmit = async (data) => {
    setSubmitting(true);
    setErrorMessage('');
    try {
      await api.post('/auth/reset-password', {
        token,
        newPassword: data.newPassword,
      });
      toast.success('Password reset successfully. Please sign in.');
      navigate('/login');
    } catch (error) {
      const msg =
        error.response?.data?.message || 'Unable to reset password. Please try again.';
      setErrorMessage(msg);
      toast.error(msg);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <AuthLayout
      title="Choose a new password"
      subtitle={
        <Link to="/login" className="inline-flex items-center gap-1 font-medium text-indigo-600 hover:text-indigo-500">
          <ArrowLeft className="h-3.5 w-3.5" /> Back to sign in
        </Link>
      }
    >
      <div className="space-y-5">
        {!token ? (
          <div className="space-y-5">
            <div className="flex items-start gap-3 rounded-lg bg-red-50 px-3 py-2">
              <span className="mt-0.5 shrink-0 text-red-600">
                <AlertCircle className="h-5 w-5" />
              </span>
              <div>
                <p className="text-sm font-medium text-red-900">Invalid reset link</p>
                <p className="text-xs text-red-700">
                  No reset token was provided. Please request a new reset link.
                </p>
              </div>
            </div>
            <Link
              to="/forgot-password"
              className="w-full flex justify-center items-center py-2 px-4 border border-transparent rounded-md shadow-sm text-sm font-medium text-white bg-indigo-600 hover:bg-indigo-700 focus:outline-none focus:ring-2 focus:ring-offset-2 focus:ring-indigo-500"
            >
              Request a new link
            </Link>
          </div>
        ) : (
          <form className="space-y-5" onSubmit={resetSubmit(onSubmit)}>
            <div className="flex items-start gap-3 rounded-lg bg-indigo-50 px-3 py-2">
              <span className="mt-0.5 shrink-0 text-indigo-600">
                <ShieldCheck className="h-5 w-5" />
              </span>
              <div>
                <p className="text-sm font-medium text-indigo-900">Reset your password</p>
                <p className="text-xs text-indigo-700">
                  This link is single-use and expires after 30 minutes. At least 8 characters,
                  one uppercase letter, and one number.
                </p>
              </div>
            </div>

            {errorMessage && (
              <div className="flex items-start gap-3 rounded-lg bg-red-50 px-3 py-2">
                <span className="mt-0.5 shrink-0 text-red-600">
                  <AlertCircle className="h-5 w-5" />
                </span>
                <p className="text-sm text-red-800">{errorMessage}</p>
              </div>
            )}

            <Input
              label="New password"
              type="password"
              icon={Lock}
              placeholder="••••••••"
              error={resetForm.formState.errors.newPassword}
              {...resetForm.register('newPassword')}
            />
            <Input
              label="Confirm new password"
              type="password"
              icon={Lock}
              placeholder="••••••••"
              error={resetForm.formState.errors.confirmPassword}
              {...resetForm.register('confirmPassword')}
            />
            <button
              type="submit"
              disabled={submitting}
              className="w-full flex justify-center items-center py-2 px-4 border border-transparent rounded-md shadow-sm text-sm font-medium text-white bg-indigo-600 hover:bg-indigo-700 focus:outline-none focus:ring-2 focus:ring-offset-2 focus:ring-indigo-500 disabled:opacity-50 disabled:cursor-not-allowed"
            >
              {submitting ? <Loader2 className="animate-spin h-4 w-4" /> : 'Reset password'}
            </button>
            <p className="text-center text-sm text-gray-500">
              <Link to="/forgot-password" className="font-medium text-indigo-600 hover:text-indigo-500">
                Request a new reset link
              </Link>
            </p>
          </form>
        )}
      </div>
    </AuthLayout>
  );
}
