import { QueryClient } from '@tanstack/react-query';
import { api } from '../api/axios';
import { useAuthStore } from '../store/authStore';

export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      // Never retry on 403/401 — these are permission errors, not transient failures
      retry: (failureCount, error: any) => {
        const status = error?.response?.status;
        if (status === 403 || status === 401) return false;
        return failureCount < 1;
      },
      refetchOnWindowFocus: false,
      staleTime: 1000 * 30,
      // Never throw unhandled network errors to React rendering boundary
      throwOnError: false,
    },
    mutations: {
      // Don't auto-throw on mutations — let each mutation's onError handle it
      throwOnError: false,
    },
  },
});

/**
 * Clears server tokens (best-effort), Zustand auth store, React Query cache,
 * and legacy shared localStorage entries so no stale session data survives logout.
 */
export async function performLogout(revokeOnServer = true): Promise<void> {
  const token = useAuthStore.getState().token;
  if (revokeOnServer && token) {
    try {
      await api.post('/auth/logout');
    } catch {
      // Continue local logout even if token already expired or server unreachable
    }
  }
  useAuthStore.getState().logout();
  queryClient.clear();
  try {
    localStorage.removeItem('campus_access_shift_history');
  } catch {
    // ignore storage errors
  }
}
