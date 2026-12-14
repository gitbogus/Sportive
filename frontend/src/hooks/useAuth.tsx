import { createContext, type ReactNode, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { authApi } from '../api';
import { SESSION_EXPIRED_EVENT } from '../api/client';
import type { Member } from '../types';

interface AuthState {
  member: Member | null;
  ready: boolean;
  login: (loginId: string, password: string) => Promise<Member>;
  logout: () => Promise<void>;
  logoutAll: () => Promise<void>;
  setMember: (m: Member | null) => void;
}

const AuthContext = createContext<AuthState | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [member, setMember] = useState<Member | null>(null);
  const [ready, setReady] = useState(false);
  const qc = useQueryClient();

  useEffect(() => {
    if (!authApi.hasToken()) {
      setReady(true);
      return;
    }
    authApi
      .me()
      .then(setMember)
      // 만료된 토큰은 요청 단계에서 한 번 갱신을 시도한다. 그래도 실패하면 이 기기의 토큰만 지운다
      .catch(() => authApi.clearLocal())
      .finally(() => setReady(true));
  }, []);

  // Refresh 토큰까지 만료 · 폐기되면 로그아웃 상태로
  useEffect(() => {
    const onExpired = () => {
      qc.clear();
      setMember(null);
    };
    window.addEventListener(SESSION_EXPIRED_EVENT, onExpired);
    return () => window.removeEventListener(SESSION_EXPIRED_EVENT, onExpired);
  }, [qc]);

  const login = useCallback(
    async (loginId: string, password: string) => {
      const m = await authApi.login(loginId, password);
      qc.clear();
      setMember(m);
      return m;
    },
    [qc],
  );

  const logout = useCallback(async () => {
    await authApi.logout();
    qc.clear();
    setMember(null);
  }, [qc]);

  const logoutAll = useCallback(async () => {
    await authApi.logoutAll();
    qc.clear();
    setMember(null);
  }, [qc]);

  const value = useMemo(() => ({ member, ready, login, logout, logoutAll, setMember }), [member, ready, login, logout, logoutAll]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
