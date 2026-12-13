import { type FormEvent, type KeyboardEvent, useEffect, useRef, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { productApi } from '../api';
import { useToast } from '../hooks/useToast';
import type { Suggestion } from '../types';

/** 입력이 멈추고 delay 뒤의 값 */
function useDebounced<T>(value: T, delay: number) {
  const [v, setV] = useState(value);
  useEffect(() => {
    const t = setTimeout(() => setV(value), delay);
    return () => clearTimeout(t);
  }, [value, delay]);
  return v;
}

/** 일치하는 부분을 굵게 */
function Highlight({ text, keyword }: { text: string; keyword: string }) {
  const i = text.toLowerCase().indexOf(keyword.toLowerCase());
  if (!keyword || i < 0) return <>{text}</>;
  return (
    <>
      {text.slice(0, i)}
      <mark>{text.slice(i, i + keyword.length)}</mark>
      {text.slice(i + keyword.length)}
    </>
  );
}

/**
 * 헤더 검색창 + 자동완성 (UX-001).
 * 2자 이상 입력하고 300ms 멈추면 브랜드·상품명 추천 최대 8개. ↑↓ 로 고르고 Enter, Esc 로 닫기.
 */
export function SearchBox() {
  const navigate = useNavigate();
  const location = useLocation();
  const [params] = useSearchParams();
  const toast = useToast();
  const [q, setQ] = useState(params.get('q') ?? '');
  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(-1);
  const boxRef = useRef<HTMLDivElement>(null);
  const keyword = useDebounced(q.trim(), 300);

  const { data: suggestions = [] } = useQuery({
    queryKey: ['suggest', keyword],
    queryFn: () => productApi.suggest(keyword),
    enabled: keyword.length >= 2,
    staleTime: 60_000,
  });
  const list = keyword.length >= 2 && q.trim() === keyword ? suggestions : [];
  const showList = open && list.length > 0;

  useEffect(() => {
    setOpen(false);
    setActive(-1);
    setQ(params.get('q') ?? '');
  }, [location.pathname, location.search, params]);

  useEffect(() => setActive(-1), [keyword]);

  useEffect(() => {
    const close = (e: MouseEvent) => {
      if (boxRef.current && !boxRef.current.contains(e.target as Node)) setOpen(false);
    };
    document.addEventListener('mousedown', close);
    return () => document.removeEventListener('mousedown', close);
  }, []);

  const go = (s: Suggestion) => {
    setOpen(false);
    if (s.type === 'PRODUCT' && s.productId) navigate(`/products/${s.productId}`);
    else navigate(`/products?q=${encodeURIComponent(s.text)}`);
  };

  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (showList && active >= 0) {
      go(list[active]);
      return;
    }
    const k = q.trim();
    if (k.length < 2) {
      toast('검색어는 2자 이상 입력해 주세요.', 'error');
      return;
    }
    setOpen(false);
    navigate(`/products?q=${encodeURIComponent(k)}`);
  };

  const onKeyDown = (e: KeyboardEvent<HTMLInputElement>) => {
    if (e.key === 'Escape') {
      setOpen(false);
      return;
    }
    if (!list.length || (e.key !== 'ArrowDown' && e.key !== 'ArrowUp')) return;
    e.preventDefault();
    setOpen(true);
    setActive((i) => (e.key === 'ArrowDown' ? (i + 1) % list.length : i <= 0 ? list.length - 1 : i - 1));
  };

  return (
    <div className="search-box" ref={boxRef}>
      <form className="search" role="search" onSubmit={onSubmit}>
        <label htmlFor="header-search" className="sr-only">
          상품 검색
        </label>
        <input
          id="header-search"
          type="search"
          placeholder="상품명 또는 브랜드 검색"
          autoComplete="off"
          value={q}
          onChange={(e) => {
            setQ(e.target.value);
            setActive(-1);
            setOpen(true);
          }}
          onFocus={() => setOpen(true)}
          onKeyDown={onKeyDown}
          aria-controls="search-suggest"
          aria-autocomplete="list"
          aria-activedescendant={showList && active >= 0 ? `search-suggest-${active}` : undefined}
          data-testid="header-search-input"
        />
        <button type="submit" aria-label="검색" data-testid="header-search-btn">
          <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true">
            <circle cx="11" cy="11" r="7" fill="none" stroke="currentColor" strokeWidth="2" />
            <path d="M20 20l-4-4" stroke="currentColor" strokeWidth="2" strokeLinecap="round" />
          </svg>
        </button>
      </form>
      {showList && (
        <ul className="suggest" id="search-suggest" role="listbox" aria-label="검색어 추천" data-testid="search-suggest">
          {list.map((s, i) => (
            <li
              key={`${s.type}-${s.productId ?? s.text}`}
              id={`search-suggest-${i}`}
              role="option"
              aria-selected={i === active}
              className={`suggest__item ${i === active ? 'is-active' : ''}`}
              onMouseDown={(e) => e.preventDefault()}
              onMouseEnter={() => setActive(i)}
              onClick={() => go(s)}
              data-testid="search-suggest-item"
              data-type={s.type}
            >
              <span className={`suggest__type suggest__type--${s.type.toLowerCase()}`}>{s.type === 'BRAND' ? '브랜드' : '상품'}</span>
              <span className="suggest__text">
                <Highlight text={s.text} keyword={keyword} />
              </span>
              {s.brand && <span className="suggest__brand">{s.brand}</span>}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
