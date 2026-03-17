import { QueryClientProvider } from '@tanstack/react-query';
import { BrowserRouter } from 'react-router-dom';
import { Toaster } from 'react-hot-toast';
import { queryClient } from './lib/queryClient';
import AuthProvider from './components/common/AuthProvider';
import AppRoutes from './routes/AppRoutes';
import ErrorBoundary from './components/common/ErrorBoundary';
import LoadingSpinner from './components/common/LoadingSpinner';

function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <BrowserRouter basename={import.meta.env.BASE_URL}>
        <AuthProvider>
          <ErrorBoundary
            fallback={({ error }) => (
              <div className="min-h-screen flex items-center justify-center p-6">
                <div className="max-w-lg text-center space-y-3">
                  <LoadingSpinner message="Something went wrong loading this page." />
                  <p className="text-sm text-gray-500">
                    {error?.message || 'Please refresh the page and try again.'}
                  </p>
                </div>
              </div>
            )}
          >
            <AppRoutes />
          </ErrorBoundary>
          <Toaster position="top-right" />
        </AuthProvider>
      </BrowserRouter>
    </QueryClientProvider>
  );
}

export default App;
