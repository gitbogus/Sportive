import { useEffect, useRef, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useLocation, useNavigate } from 'react-router-dom';
import { notificationApi } from '../api';
import type { AppNotification } from '../types';
import { formatDateTime } from '../utils/format';

/** 헤더 알림 종 + 안 읽은 수 배지 + 알림 목록 (RST-003). 알림을 누르면 읽음 처리 후 해당 화면으로 이동 */
export function NotificationBell() {
  const qc = useQueryClient();
  const navigate = useNavigate();
  const location = useLocation();
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);

  const unread = useQuery({ queryKey: ['notifications', 'unread'], queryFn: notificationApi.unread, refetchInterval: 60_000 });
  const list = useQuery({ queryKey: ['notifications', 'list'], queryFn: () => notificationApi.list(0), enabled: open });
  const count = unread.data?.unread ?? 0;

  const refresh = () => qc.invalidateQueries({ queryKey: ['notifications'] });
  const read = useMutation({ mutationFn: (id: number) => notificationApi.read(id), onSuccess: refresh });
  const readAll = useMutation({ mutationFn: notificationApi.readAll, onSuccess: refresh });

  useEffect(() => setOpen(false), [location.pathname]);
  useEffect(() => {
    const close = (e: MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) setOpen(false);
    };
    document.addEventListener('mousedown', close);
    return () => document.removeEventListener('mousedown', close);
  }, []);

  const onItem = (n: AppNotification) => {
    if (!n.read) read.mutate(n.notificationId);
    setOpen(false);
    if (n.linkUrl) navigate(n.linkUrl);
  };

  return (
    <div className="noti" ref={ref}>
      <button
        type="button"
        className="noti__btn"
        aria-label={`알림 ${count}개 안 읽음`}
        aria-expanded={open}
        onClick={() => setOpen((v) => !v)}
        data-testid="header-noti-btn"
      >
        <svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true">
          <path d="M6 16V11a6 6 0 0112 0v5l1.5 2h-15z" fill="none" stroke="currentColor" strokeWidth="2" strokeLinejoin="round" />
          <path d="M10 20a2 2 0 004 0" fill="none" stroke="currentColor" strokeWidth="2" />
        </svg>
        {count > 0 && (
          <span className="noti__badge" data-testid="header-noti-count">
            {count > 99 ? '99+' : count}
          </span>
        )}
      </button>
      {open && (
        <div className="noti__panel" role="dialog" aria-label="알림" data-testid="noti-panel">
          <div className="noti__head">
            <strong>알림</strong>
            {count > 0 && (
              <button type="button" className="link-btn" onClick={() => readAll.mutate()} data-testid="noti-read-all-btn">
                모두 읽음
              </button>
            )}
          </div>
          {list.isLoading && <p className="noti__empty">불러오는 중…</p>}
          {list.data && list.data.content.length === 0 && (
            <p className="noti__empty" data-testid="noti-empty">
              새 알림이 없습니다.
              <br />
              품절 상품에 재입고 알림을 신청해 보세요.
            </p>
          )}
          {list.data && list.data.content.length > 0 && (
            <ul className="noti__list">
              {list.data.content.map((n) => (
                <li key={n.notificationId}>
                  <button type="button" className={`noti__item ${n.read ? '' : 'is-unread'}`} onClick={() => onItem(n)} data-testid="noti-item">
                    <span className="noti__title">{n.title}</span>
                    <span className="noti__msg">{n.message}</span>
                    <span className="noti__time">{formatDateTime(n.createdAt)}</span>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}
    </div>
  );
}
