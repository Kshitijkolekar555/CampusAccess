import React, { useEffect } from 'react';
import { BrowserRouter } from 'react-router-dom';
import { QueryClientProvider } from '@tanstack/react-query';
import { Toaster } from 'sonner';
import { AppRoutes } from './router/AppRoutes';
import { queryClient } from './lib/queryClient';
import { useAuthStore } from './store/authStore';

export const App: React.FC = () => {
  useEffect(() => {
    const onStorage = (e: StorageEvent) => {
      if (e.key === 'campus-access-auth') {
        queryClient.clear();
        if (!e.newValue) {
          useAuthStore.getState().logout();
          return;
        }
        try {
          const parsed = JSON.parse(e.newValue);
          if (!parsed?.state?.isAuthenticated) {
            useAuthStore.getState().logout();
          }
        } catch {
          useAuthStore.getState().logout();
        }
      }
    };
    window.addEventListener('storage', onStorage);
    return () => window.removeEventListener('storage', onStorage);
  }, []);

  return (
    <QueryClientProvider client={queryClient}>
      <BrowserRouter>
        <AppRoutes />
        <Toaster position="top-right" richColors closeButton />
      </BrowserRouter>
    </QueryClientProvider>
  );
};

export default App;
