// RCV-001 최근 본 상품: 브라우저 저장소(localStorage)에 상품 번호만 최대 20개 저장한다. 서버에는 저장하지 않는다.
// 같은 상품을 다시 보면 맨 앞으로 옮긴다. 판매 종료 상품은 표시할 때 서버 응답에서 빠진다 (RCV-002).
import { useMemo, useSyncExternalStore } from 'react';

export const RECENT_KEY = 'sportive.recentlyViewed';
export const RECENT_MAX = 20;
const EVENT = 'sportive:recently-viewed';

function parse(text: string | null): number[] {
  try {
    const raw = JSON.parse(text ?? '[]');
    return Array.isArray(raw) ? raw.filter((x): x is number => Number.isInteger(x) && x > 0).slice(0, RECENT_MAX) : [];
  } catch {
    return [];
  }
}

const read = () => parse(localStorage.getItem(RECENT_KEY));

function write(ids: number[]) {
  try {
    localStorage.setItem(RECENT_KEY, JSON.stringify(ids.slice(0, RECENT_MAX)));
  } catch {
    // 저장소를 쓸 수 없는 환경(사생활 보호 모드 등)에서는 기록하지 않는다
  }
  window.dispatchEvent(new Event(EVENT));
}

export function addRecentlyViewed(productId: number) {
  if (!Number.isInteger(productId) || productId <= 0) return;
  const ids = read();
  if (ids[0] === productId) return;
  write([productId, ...ids.filter((id) => id !== productId)]);
}

export function removeRecentlyViewed(productId: number) {
  write(read().filter((id) => id !== productId));
}

export function clearRecentlyViewed() {
  write([]);
}

function subscribe(onChange: () => void) {
  const onStorage = (e: StorageEvent) => e.key === RECENT_KEY && onChange(); // 다른 탭에서 바뀐 경우
  window.addEventListener(EVENT, onChange);
  window.addEventListener('storage', onStorage);
  return () => {
    window.removeEventListener(EVENT, onChange);
    window.removeEventListener('storage', onStorage);
  };
}

const snapshot = () => localStorage.getItem(RECENT_KEY) ?? '[]';

/** 최근 본 상품 번호 (최신순). 저장소가 바뀌면 다시 그린다 */
export function useRecentlyViewedIds(): number[] {
  const raw = useSyncExternalStore(subscribe, snapshot, () => '[]');
  return useMemo(() => parse(raw), [raw]);
}
