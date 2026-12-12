// 공통 UI 상태(3-5): 로딩·빈 화면·오류, 그리고 작은 공용 컴포넌트들
import { type InputHTMLAttributes, type ReactNode, useEffect, useId, useRef } from 'react';
import { Link } from 'react-router-dom';
import type { OrderStatus } from '../types';
import { ORDER_STATUS_LABEL } from '../utils/format';

export function Spinner({ label = '불러오는 중' }: { label?: string }) {
  return <span className="spinner" role="progressbar" aria-label={label} />;
}

export function PageLoading() {
  return (
    <div className="page-loading" data-testid="page-loading">
      <Spinner />
    </div>
  );
}

export function SkeletonGrid({ count = 8 }: { count?: number }) {
  return (
    <div className="product-grid" aria-busy="true" aria-label="상품 불러오는 중">
      {Array.from({ length: count }, (_, i) => (
        <div key={i} className="skeleton-card" data-testid="skeleton-card">
          <div className="skeleton skeleton--image" />
          <div className="skeleton skeleton--line short" />
          <div className="skeleton skeleton--line" />
          <div className="skeleton skeleton--line short" />
        </div>
      ))}
    </div>
  );
}

export function EmptyState({ title, description, action, testId = 'empty-state' }: { title: string; description?: string; action?: ReactNode; testId?: string }) {
  return (
    <div className="state-box" data-testid={testId}>
      <p className="state-box__title">{title}</p>
      {description && <p className="state-box__desc">{description}</p>}
      {action}
    </div>
  );
}

export function ErrorState({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return (
    <div className="state-box state-box--error" role="alert" data-testid="error-state">
      <p className="state-box__title">문제가 발생했습니다</p>
      <p className="state-box__desc">{message}</p>
      {onRetry && (
        <button type="button" className="btn btn--secondary" onClick={onRetry} data-testid="error-retry-btn">
          다시 시도
        </button>
      )}
    </div>
  );
}

export function Pagination({ page, totalPages, onChange, testId = 'pagination' }: { page: number; totalPages: number; onChange: (p: number) => void; testId?: string }) {
  if (totalPages <= 1) return null;
  const start = Math.max(0, Math.min(page - 2, totalPages - 5));
  const pages = Array.from({ length: Math.min(5, totalPages) }, (_, i) => start + i);
  return (
    <nav className="pagination" aria-label="페이지 이동" data-testid={testId}>
      <button type="button" onClick={() => onChange(page - 1)} disabled={page <= 0} aria-label="이전 페이지">
        ‹
      </button>
      {pages.map((p) => (
        <button key={p} type="button" onClick={() => onChange(p)} aria-current={p === page ? 'page' : undefined} className={p === page ? 'is-active' : ''}>
          {p + 1}
        </button>
      ))}
      <button type="button" onClick={() => onChange(page + 1)} disabled={page >= totalPages - 1} aria-label="다음 페이지">
        ›
      </button>
    </nav>
  );
}

export function QuantityStepper({ value, min = 1, max, onChange, disabled, testIdPrefix }: { value: number; min?: number; max: number; onChange: (v: number) => void; disabled?: boolean; testIdPrefix: string }) {
  return (
    <div className="stepper" role="group" aria-label="수량">
      <button type="button" onClick={() => onChange(value - 1)} disabled={disabled || value <= min} aria-label="수량 감소" data-testid={`${testIdPrefix}-minus-btn`}>
        −
      </button>
      <span className="stepper__value" data-testid={`${testIdPrefix}-value`}>
        {value}
      </span>
      <button type="button" onClick={() => onChange(value + 1)} disabled={disabled || value >= max} aria-label="수량 증가" data-testid={`${testIdPrefix}-plus-btn`}>
        +
      </button>
    </div>
  );
}

type FieldProps = InputHTMLAttributes<HTMLInputElement> & { label: string; error?: string; hint?: string; testId: string };

export function Field({ label, error, hint, testId, ...input }: FieldProps) {
  const id = useId();
  return (
    <div className={`field ${error ? 'has-error' : ''}`}>
      <label htmlFor={id}>{label}</label>
      <input id={id} aria-invalid={!!error} aria-describedby={error ? `${id}-err` : undefined} data-testid={testId} {...input} />
      {hint && !error && <p className="field__hint">{hint}</p>}
      {error && (
        <p className="field__error" id={`${id}-err`} data-testid={`${testId}-error`}>
          {error}
        </p>
      )}
    </div>
  );
}

export function Modal({ title, onClose, children, testId, wide }: { title: string; onClose: () => void; children: ReactNode; testId: string; wide?: boolean }) {
  const ref = useRef<HTMLDivElement>(null);
  // onClose 는 부모가 렌더링할 때마다 새 함수일 수 있다. 의존성에 넣으면 입력할 때마다 효과가 다시 돌아
  // 모달로 포커스를 빼앗아 textarea 에 글자가 입력되지 않는다 → 최신 onClose 는 ref 로 보관하고, 포커스는 열릴 때 한 번만
  const onCloseRef = useRef(onClose);
  onCloseRef.current = onClose;
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && onCloseRef.current();
    window.addEventListener('keydown', onKey);
    ref.current?.focus();
    return () => window.removeEventListener('keydown', onKey);
  }, []);
  return (
    <div className="modal-backdrop" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className={`modal ${wide ? 'modal--wide' : ''}`} role="dialog" aria-modal="true" aria-label={title} data-testid={testId} tabIndex={-1} ref={ref}>
        <div className="modal__head">
          <h2>{title}</h2>
          <button type="button" className="icon-btn" onClick={onClose} aria-label="닫기">
            ✕
          </button>
        </div>
        <div className="modal__body">{children}</div>
      </div>
    </div>
  );
}

export function StatusBadge({ status }: { status: OrderStatus }) {
  return (
    <span className={`status-badge status-badge--${status.toLowerCase()}`} data-testid="order-status-badge" data-status={status}>
      {ORDER_STATUS_LABEL[status]}
    </span>
  );
}

export function Stars({ rating, size = 'sm' }: { rating: number; size?: 'sm' | 'lg' }) {
  return (
    <span className={`stars stars--${size}`} aria-label={`평점 ${rating}점`}>
      <span className="stars__fill" style={{ width: `${(rating / 5) * 100}%` }} aria-hidden="true">
        ★★★★★
      </span>
      <span aria-hidden="true">★★★★★</span>
    </span>
  );
}

export function NotFoundView() {
  return (
    <div className="container">
      <div className="status-page" data-testid="not-found-page">
        <p className="status-page__code">404</p>
        <h1>페이지를 찾을 수 없습니다</h1>
        <p>주소가 잘못되었거나 삭제된 페이지입니다.</p>
        <Link to="/" className="btn btn--primary">
          메인으로 이동
        </Link>
      </div>
    </div>
  );
}

export function ForbiddenView() {
  return (
    <div className="container">
      <div className="status-page" data-testid="forbidden-page">
        <p className="status-page__code">403</p>
        <h1>접근 권한이 없습니다</h1>
        <p>이 페이지를 볼 수 있는 권한이 없습니다.</p>
        <Link to="/" className="btn btn--primary">
          메인으로 이동
        </Link>
      </div>
    </div>
  );
}
