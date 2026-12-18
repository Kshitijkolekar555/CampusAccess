import { create } from 'zustand';
import { createJSONStorage, persist, StateStorage } from 'zustand/middleware';
import type { User, UserRole } from '../types';

const AUTH_STORAGE_KEY = 'campus-access-auth';
const SESSION_ONLY_KEY = 'campus-access-session-only';

export const setAuthPersistenceMode = (rememberMe: boolean) => {
  if (typeof window === 'undefined') return;
  if (rememberMe) {
    sessionStorage.removeItem(SESSION_ONLY_KEY);
    sessionStorage.removeItem(AUTH_STORAGE_KEY);
  } else {
    sessionStorage.setItem(SESSION_ONLY_KEY, 'true');
    localStorage.removeItem(AUTH_STORAGE_KEY);
  }
};

const adaptiveAuthStorage: StateStorage = {
  getItem: (name) => {
    if (typeof window === 'undefined') return null;
    if (sessionStorage.getItem(SESSION_ONLY_KEY) === 'true' || sessionStorage.getItem(name)) {
      return sessionStorage.getItem(name);
    }
    return localStorage.getItem(name);
  },
  setItem: (name, value) => {
    if (typeof window === 'undefined') return;
    if (sessionStorage.getItem(SESSION_ONLY_KEY) === 'true') {
      sessionStorage.setItem(name, value);
      localStorage.removeItem(name);
    } else {
      localStorage.setItem(name, value);
      sessionStorage.removeItem(name);
    }
  },
  removeItem: (name) => {
    if (typeof window === 'undefined') return;
    localStorage.removeItem(name);
    sessionStorage.removeItem(name);
    sessionStorage.removeItem(SESSION_ONLY_KEY);
  },
};

interface AuthState {
  user: User | null;
  token: string | null;
  refreshToken: string | null;
  isAuthenticated: boolean;
  setAuth: (user: User, token: string, refreshToken: string) => void;
  setTokens: (token: string, refreshToken: string) => void;
  setUser: (user: User) => void;
  logout: () => void;
}

const normalizeRole = (role: UserRole): UserRole => {
  return role === 'GUARD' ? 'SECURITY_GUARD' : role;
};

export const useAuthStore = create<AuthState>()(
  persist(
    (set) => ({
      user: null,
      token: null,
      refreshToken: null,
      isAuthenticated: false,

      setAuth: (user, token, refreshToken) => {
        const normalizedUser = user
          ? { ...user, role: normalizeRole(user.role) }
          : user;
        set({
          user: normalizedUser,
          token,
          refreshToken,
          isAuthenticated: true,
        });
      },

      setTokens: (token, refreshToken) =>
        set({
          token,
          refreshToken,
          isAuthenticated: true,
        }),

      setUser: (user) => {
        const normalizedUser = user
          ? { ...user, role: normalizeRole(user.role) }
          : user;
        set({ user: normalizedUser });
      },

      logout: () => {
        set({
          user: null,
          token: null,
          refreshToken: null,
          isAuthenticated: false,
        });
        if (typeof window !== 'undefined') {
          localStorage.removeItem(AUTH_STORAGE_KEY);
          sessionStorage.removeItem(AUTH_STORAGE_KEY);
          sessionStorage.removeItem(SESSION_ONLY_KEY);
        }
      },
    }),
    {
      name: AUTH_STORAGE_KEY,
      storage: createJSONStorage(() => adaptiveAuthStorage),
    }
  )
);
