import { Link, useNavigate } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { Lock, ArrowRight, Loader2, KeyRound } from 'lucide-react';
import AuthLayout from '../../features/auth/AuthLayout';
import Input from '../../components/ui/Input';
import toast from 'react-hot-toast';
import api from '../../lib/axios';
import { useAuth } from '../../hooks/useAuth';

export default function InstructorLoginPage() {
  const navigate = useNavigate();
  const { login } = useAuth();
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm({
    defaultValues: {
      authId: '',
      password: '',
    },
  });

  const onSubmit = async (data) => {
    try {
      const response = await api.post('/auth/login/instructor', {
        authId: data.authId,
        password: data.password,
      });

      const { role, userId, authId, message } = response.data || {};
      login({ role, userId, authId });
      toast.success(message || 'Instructor login successful');
      navigate('/instructor/dashboard');
    } catch (error) {
      const apiMessage = error.response?.data?.message || 'Instructor login failed';
      toast.error(apiMessage);
    }
  };

  return (
    <AuthLayout
      title="Instructor Portal"
      subtitle={
        <>
          Faculty account? <Link to="/faculty/login" className="font-medium text-indigo-600 hover:text-indigo-500">Use faculty login</Link>
        </>
      }
    >
      <form className="space-y-6" onSubmit={handleSubmit(onSubmit)}>
        <Input
          label="Instructor Authentication ID"
          type="text"
          icon={KeyRound}
          placeholder="INS-XXXXXXXX"
          error={errors.authId}
          {...register('authId', { required: 'Authentication ID is required' })}
        />

        <Input
          label="Password"
          type="password"
          icon={Lock}
          placeholder="••••••••"
          error={errors.password}
          {...register('password', { required: 'Password is required' })}
        />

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
              Sign in as Instructor
              <ArrowRight className="ml-2 h-4 w-4" />
            </>
          )}
        </button>
      </form>
    </AuthLayout>
  );
}
