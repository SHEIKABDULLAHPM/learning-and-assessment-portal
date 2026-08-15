import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { Mail, Loader2, ArrowLeft, Inbox, ExternalLink } from 'lucide-react';
import { forgotPasswordSchema } from '../../features/auth/schemas';
import AuthLayout from '../../features/auth/AuthLayout';
import Input from '../../components/ui/Input';
import toast from 'react-hot-toast';
import api from '../../lib/axios';

const RESEND_COOLDOWN_SECONDS = 60;

function StepBanner({ icon, title, hint }) {
  return (
    <div className="mb-4 flex items-start gap-3 rounded-lg bg-indigo-50 px-3 py-2">
      <span className="mt-0.5 shrink-0 text-indigo-600">{icon}</span>
      <div>
        <p className="text-sm font-medium text-indigo-900">{title}</p>
        <p className="text-xs text-indigo-700">{hint}</p>
      </div>
    </div>
  );
}

/**
 * Forgot Password / password reset request.
 * Single step:
 *   1. email -> POST /auth/forgot-password
 *
 * A secure, single-use, time-limited reset link is emailed to the address. The
 * user then opens the link (/reset-password?token=...) handled by
 * ResetPasswordPage. No OTP is involved.
 */
export default function ForgotPasswordPage() {
  const [email, setEmail] = useState('');
  const [sent, setSent] = useState(false);
  const [resendIn, setResendIn] = useState(0);

  const emailForm = useForm({ resolver: zodResolver(forgotPasswordSchema) });
  const { handleSubmit: emailSubmit } = emailForm;

  // Countdown for the "Resend link" button, driven entirely by state so no ref
  // is needed. Each tick schedules its own follow-up via a timeout in an effect.
  useEffect(() => {
    if (resendIn <= 0) return undefined;
    const timer = setTimeout(() => setResendIn((s) => s - 1), 1000);
    return () => clearTimeout(timer);
  }, [resendIn]);

  const requestResetLink = async (targetEmail, { silent } = {}) => {
    try {
      await api.post('/auth/forgot-password', { email: targetEmail });
      if (!silent) {
        toast.success('If an account exists for that email, a password reset link has been sent.');
      }
      setResendIn(RESEND_COOLDOWN_SECONDS);
      return true;
    } catch (error) {
      const msg = error.response?.data?.message || 'Something went wrong. Please try again.';
      if (!silent) toast.error(msg);
      return false;
    }
  };

  const onEmailSubmit = async (data) => {
    setEmail(data.email);
    const ok = await requestResetLink(data.email);
    if (ok) setSent(true);
  };

  const backToEmail = () => {
    setResendIn(0);
    setSent(false);
  };

  return (
    <AuthLayout
      title={sent ? 'Check your inbox' : 'Reset your password'}
      subtitle={
        <Link to="/login" className="inline-flex items-center gap-1 font-medium text-indigo-600 hover:text-indigo-500">
          <ArrowLeft className="h-3.5 w-3.5" /> Back to sign in
        </Link>
      }
    >
      <div className="space-y-5">
        {!sent && (
          <form className="space-y-5" onSubmit={emailSubmit(onEmailSubmit)}>
            <StepBanner
              icon={<Mail className="h-5 w-5" />}
              title="Enter your account email"
              hint="We'll email you a secure, single-use password reset link."
            />
            <Input
              label="Email address"
              type="email"
              icon={Mail}
              placeholder="you@example.com"
              error={emailForm.formState.errors.email}
              {...emailForm.register('email')}
            />
            <button
              type="submit"
              disabled={emailForm.formState.isSubmitting}
              className="w-full flex justify-center items-center py-2 px-4 border border-transparent rounded-md shadow-sm text-sm font-medium text-white bg-indigo-600 hover:bg-indigo-700 focus:outline-none focus:ring-2 focus:ring-offset-2 focus:ring-indigo-500 disabled:opacity-50 disabled:cursor-not-allowed"
            >
              {emailForm.formState.isSubmitting ? (
                <Loader2 className="animate-spin h-4 w-4" />
              ) : (
                'Send reset link'
              )}
            </button>
          </form>
        )}

        {sent && (
          <div className="space-y-5">
            <StepBanner
              icon={<Inbox className="h-5 w-5" />}
              title={`Reset link sent to ${email}`}
              hint="The link is single-use and expires in 30 minutes. Open it from your inbox to choose a new password."
            />
            <div className="rounded-lg bg-gray-50 border border-gray-200 px-4 py-3 text-sm text-gray-600">
              <p className="flex items-start gap-2">
                <ExternalLink className="mt-0.5 h-4 w-4 shrink-0 text-gray-400" />
                <span>
                  If you don't see the email, check your spam or junk folder. If it doesn't arrive
                  within a few minutes, you can resend the link below.
                </span>
              </p>
            </div>
            <div className="flex items-center justify-between text-sm">
              <button
                type="button"
                onClick={backToEmail}
                className="font-medium text-gray-500 hover:text-gray-700"
              >
                Change email
              </button>
              <button
                type="button"
                disabled={resendIn > 0}
                onClick={async () => {
                  const ok = await requestResetLink(email, { silent: true });
                  if (ok) toast.success('A new reset link has been sent.');
                }}
                className="font-medium text-indigo-600 hover:text-indigo-500 disabled:text-gray-400 disabled:cursor-not-allowed"
              >
                {resendIn > 0 ? `Resend link in ${resendIn}s` : 'Resend link'}
              </button>
            </div>
            <p className="text-center text-sm text-gray-500">
              <Link to="/login" className="font-medium text-indigo-600 hover:text-indigo-500">
                Sign in instead
              </Link>
            </p>
          </div>
        )}
      </div>
    </AuthLayout>
  );
}
