import type { ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '../hooks/useAuth';
import { ForbiddenView, PageLoading } from '../components/ui';

/** 미로그인 → 로그인 화면 이동 후 원래 화면으로 복귀 (3-5) */
export function RequireAuth({ children }: { children: ReactNode }) {
  const { member, ready } = useAuth();
  const location = useLocation();
  if (!ready) return <PageLoading />;
  if (!member) return <Navigate to="/login" replace state={{ from: location }} />;
  return <>{children}</>;
}

/** 일반회원의 관리자 화면 접근 차단 (NFR-005, TC-109) */
export function RequireAdmin({ children }: { children: ReactNode }) {
  const { member, ready } = useAuth();
  const location = useLocation();
  if (!ready) return <PageLoading />;
  if (!member) return <Navigate to="/login" replace state={{ from: location }} />;
  if (member.role !== 'ADMIN') return <ForbiddenView />;
  return <>{children}</>;
}
