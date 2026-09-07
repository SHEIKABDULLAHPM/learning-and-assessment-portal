import { QueryClient } from '@tanstack/react-query';

export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      refetchOnWindowFocus: true,  // Silently refetch stale data when user returns to tab
      refetchOnReconnect: true,    // Recover data after network interruption
      staleTime: 2 * 60 * 1000,   // Cache fresh for 2 minutes before allowing background refetch
    },
  },
});