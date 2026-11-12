import { QueryClient, MutationCache } from '@tanstack/react-query';
import toast from 'react-hot-toast';

export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      refetchOnWindowFocus: true,  // Silently refetch stale data when user returns to tab
      refetchOnReconnect: true,    // Recover data after network interruption
      staleTime: 2 * 60 * 1000,   // Cache fresh for 2 minutes before allowing background refetch
    },
  },
  mutationCache: new MutationCache({
    onError: (error, _variables, _context, mutation) => {
      // If the mutation author did not provide a component-level onError callback,
      // show a helpful error toast so mutations never fail silently in the UI.
      if (!mutation.options.onError) {
        const message =
          error?.response?.data?.message ||
          error?.response?.data?.error ||
          error?.message ||
          'Operation failed. Please try again.';
        toast.error(message);
      }
    },
  }),
});
