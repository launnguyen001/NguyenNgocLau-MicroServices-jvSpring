"use client";

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
} from "react";
import { useRouter } from "next/navigation";
import { api, AUTH_STORAGE_KEY, getStoredSession } from "@/lib/api";

const AuthContext = createContext(null);

function decodeJwt(token) {
  try {
    const part = token.split(".")[1];
    if (!part) return null;
    const normalized = part.replace(/-/g, "+").replace(/_/g, "/");
    const padded = normalized.padEnd(
      normalized.length + ((4 - (normalized.length % 4)) % 4),
      "=",
    );
    const json = decodeURIComponent(
      Array.from(atob(padded))
        .map((char) => `%${char.charCodeAt(0).toString(16).padStart(2, "0")}`)
        .join(""),
    );
    return JSON.parse(json);
  } catch {
    return null;
  }
}

function buildSession(tokenResponse) {
  const claims = decodeJwt(tokenResponse.accessToken) || {};
  const roles = Array.isArray(claims.roles) ? claims.roles : [];
  const authorities = Array.isArray(claims.authorities) ? claims.authorities : [];
  return {
    accessToken: tokenResponse.accessToken,
    tokenType: tokenResponse.tokenType || "Bearer",
    expiresInSeconds: tokenResponse.expiresInSeconds,
    expiresAt: claims.exp || null,
    userId: claims.user_id || claims.sub || null,
    email: claims.email || null,
    roles,
    authorities,
  };
}

export function AuthProvider({ children }) {
  const router = useRouter();
  const [session, setSession] = useState(null);
  const [ready, setReady] = useState(false);

  useEffect(() => {
    setSession(getStoredSession());
    setReady(true);

    const handleUnauthorized = () => {
      setSession(null);
      try {
        window.localStorage.removeItem(AUTH_STORAGE_KEY);
      } catch {
        // Ignore storage errors in private browsing modes.
      }
    };

    window.addEventListener("marketplace:unauthorized", handleUnauthorized);
    return () => {
      window.removeEventListener(
        "marketplace:unauthorized",
        handleUnauthorized,
      );
    };
  }, []);

  useEffect(() => {
    if (!session?.expiresAt) return;
    const remaining = session.expiresAt * 1000 - Date.now();
    if (remaining <= 0) {
      setSession(null);
      window.localStorage.removeItem(AUTH_STORAGE_KEY);
      return;
    }
    const timer = window.setTimeout(() => {
      setSession(null);
      window.localStorage.removeItem(AUTH_STORAGE_KEY);
    }, Math.min(remaining, 2_147_483_647));
    return () => window.clearTimeout(timer);
  }, [session]);

  const persistToken = useCallback((tokenResponse) => {
    const nextSession = buildSession(tokenResponse);
    window.localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(nextSession));
    setSession(nextSession);
    return nextSession;
  }, []);

  const login = useCallback(async (identifier, password) => {
    const value = identifier.trim();
    const payload = value.includes("@")
      ? { email: value.toLowerCase(), password }
      : { phoneE164: value, password };
    const tokenResponse = await api.user.post("/auth/login", payload, { auth: false });
    return persistToken(tokenResponse);
  }, [persistToken]);

  const register = useCallback(async ({ email, phoneE164, displayName, password }) => {
    const tokenResponse = await api.user.post("/auth/register", {
      email: email?.trim().toLowerCase() || null,
      phoneE164: phoneE164?.trim() || null,
      displayName: displayName.trim(),
      password,
    }, { auth: false });
    return persistToken(tokenResponse);
  }, [persistToken]);

  const refreshSession = useCallback(async () => {
    const tokenResponse = await api.user.post("/auth/refresh", {});
    return persistToken(tokenResponse);
  }, [persistToken]);

  const logout = useCallback(() => {
    try {
      window.localStorage.removeItem(AUTH_STORAGE_KEY);
    } catch {
      // Ignore storage errors.
    }
    setSession(null);
    router.replace("/login");
  }, [router]);

  const value = useMemo(() => {
    const roles = session?.roles || [];
    const authorities = session?.authorities || [];
    return {
      session,
      ready,
      login,
      register,
      refreshSession,
      logout,
      isAuthenticated: Boolean(session),
      isAdmin: roles.includes("ADMIN"),
      hasRole: (role) => roles.includes(role),
      hasAuthority: (authority) => authorities.includes(authority),
    };
  }, [session, ready, login, register, refreshSession, logout]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error("useAuth must be used inside AuthProvider");
  }
  return context;
}
