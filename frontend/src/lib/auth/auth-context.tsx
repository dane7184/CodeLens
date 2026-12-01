"use client";

import { useQueryClient } from "@tanstack/react-query";
import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";

import { authApi, type AuthResponse, type LoginInput, type RegisterInput, type User } from "@/lib/api/auth";
import { refreshSession, setAccessToken, setRefreshHandler } from "@/lib/api/client";

type AuthStatus = "loading" | "authenticated" | "unauthenticated";

interface AuthContextValue {
  status: AuthStatus;
  user: User | null;
  login: (input: LoginInput) => Promise<void>;
  register: (input: RegisterInput) => Promise<void>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const queryClient = useQueryClient();
  const [status, setStatus] = useState<AuthStatus>("loading");
  const [user, setUser] = useState<User | null>(null);

  const applySession = useCallback((session: AuthResponse) => {
    setAccessToken(session.accessToken);
    setUser(session.user);
    setStatus("authenticated");
  }, []);

  const clearSession = useCallback(() => {
    setAccessToken(null);
    setUser(null);
    setStatus("unauthenticated");
  }, []);

  useEffect(() => {
    // Lets the API client renew an expired access token transparently.
    setRefreshHandler(async () => {
      try {
        const session = await authApi.refresh();
        applySession(session);
        return session.accessToken;
      } catch {
        clearSession();
        return null;
      }
    });

    // Restore the session from the refresh cookie on first load. The handler
    // above applies or clears the session itself.
    let cancelled = false;
    void refreshSession().then((token) => {
      if (!token && !cancelled) clearSession();
    });

    return () => {
      cancelled = true;
      setRefreshHandler(null);
    };
  }, [applySession, clearSession]);

  const login = useCallback(
    async (input: LoginInput) => {
      queryClient.clear();
      applySession(await authApi.login(input));
    },
    [applySession, queryClient],
  );

  const register = useCallback(
    async (input: RegisterInput) => {
      queryClient.clear();
      applySession(await authApi.register(input));
    },
    [applySession, queryClient],
  );

  const logout = useCallback(async () => {
    try {
      await authApi.logout();
    } finally {
      clearSession();
      // Never leave one user's cached analyses around for the next.
      queryClient.clear();
    }
  }, [clearSession, queryClient]);

  const value = useMemo(
    () => ({ status, user, login, register, logout }),
    [status, user, login, register, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) throw new Error("useAuth must be used inside <AuthProvider>");
  return context;
}
