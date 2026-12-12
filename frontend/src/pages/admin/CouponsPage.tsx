// A-008 쿠폰 관리 — 쿠폰 생성(CPN-001) · 지급(CPN-002) · 중지(CPN-009) · 발급/사용 현황(CPN-010)
import { type FormEvent, useState } from 'react';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { adminApi, type AdminMemberRow, type CreateCouponInput } from '../../api';
import { useToast } from '../../hooks/useToast';
import { EmptyState, ErrorState, Field, Modal, PageLoading, Pagination } from '../../components/ui';
import { errorMessage, isApiError } from '../../api/client';
import { couponBenefit, couponCondition, formatDate, seoulDateKey, won } from '../../utils/format';
import type { Coupon, CouponIssueType, CouponStatus, DiscountType } from '../../types';

const ISSUE_TYPE_LABEL: Record<CouponIssueType, string> = { ADMIN: '관리자 지급', CODE: '코드 등록', SIGNUP: '가입 축하' };
const num = (v: string) => (v === '' ? undefined : Number(v));

function CouponForm({ onClose }: { onClose: () => void }) {
  const qc = useQueryClient();
  const toast = useToast();
  const today = seoulDateKey(new Date());
  const [form, setForm] = useState({
    name: '',
    discountType: 'FIXED' as DiscountType,
    discountValue: '',
    maxDiscount: '',
    minOrderAmount: '0',
    validFrom: today,
    validTo: '',
    validDays: '',
    issueType: 'ADMIN' as CouponIssueType,
    code: '',
    totalQuantity: '',
  });
  const [errors, setErrors] = useState<Record<string, string>>({});
  const set = (k: keyof typeof form, digits = false) => (e: { target: { value: string } }) =>
    setForm((f) => ({ ...f, [k]: digits ? e.target.value.replace(/\D/g, '') : e.target.value }));

  const create = useMutation({
    mutationFn: (input: CreateCouponInput) => adminApi.createCoupon(input),
    onSuccess: (c) => {
      qc.invalidateQueries({ queryKey: ['admin', 'coupons'] });
      toast(`쿠폰이 생성되었습니다. (${c.name})`);
      onClose();
    },
    onError: (e) => (isApiError(e) && e.errors ? setErrors(Object.fromEntries(e.errors.map((x) => [x.field, x.reason]))) : toast(errorMessage(e), 'error')),
  });

  const submit = (e: FormEvent) => {
    e.preventDefault();
    setErrors({});
    const percent = form.discountType === 'PERCENT';
    create.mutate({
      name: form.name,
      discountType: form.discountType,
      discountValue: Number(form.discountValue || 0),
      maxDiscount: percent ? num(form.maxDiscount) : undefined,
      minOrderAmount: Number(form.minOrderAmount || 0),
      validFrom: form.validFrom,
      validTo: form.validTo,
      validDays: num(form.validDays),
      issueType: form.issueType,
      code: form.issueType === 'CODE' ? form.code.toUpperCase() : undefined,
      totalQuantity: num(form.totalQuantity),
    });
  };

  return (
    <Modal title="쿠폰 생성" onClose={onClose} testId="admin-coupon-form-modal" wide>
      <form onSubmit={submit} noValidate>
        <div className="form-grid">
          <div className="span-2">
            <Field label="쿠폰 이름 *" value={form.name} onChange={set('name')} error={errors.name} maxLength={50} testId="admin-coupon-name-input" />
          </div>
          <div className={`field ${errors.discountType ? 'has-error' : ''}`}>
            <label htmlFor="cf-type">할인 방식 *</label>
            <select id="cf-type" value={form.discountType} onChange={set('discountType')} data-testid="admin-coupon-type-select">
              <option value="FIXED">정액 (원)</option>
              <option value="PERCENT">정률 (%)</option>
            </select>
          </div>
          <Field
            label={form.discountType === 'PERCENT' ? '할인율(%) * 1~90' : '할인 금액(원) *'}
            inputMode="numeric"
            value={form.discountValue}
            onChange={set('discountValue', true)}
            error={errors.discountValue}
            testId="admin-coupon-value-input"
          />
          {form.discountType === 'PERCENT' && (
            <Field label="최대 할인 금액(원)" inputMode="numeric" value={form.maxDiscount} onChange={set('maxDiscount', true)} error={errors.maxDiscount} hint="비우면 제한 없음" testId="admin-coupon-max-input" />
          )}
          <Field label="최소 주문 금액(원)" inputMode="numeric" value={form.minOrderAmount} onChange={set('minOrderAmount', true)} error={errors.minOrderAmount} hint="할인 전 상품 합계 기준" testId="admin-coupon-min-input" />
          <Field label="사용 시작일 *" type="date" value={form.validFrom} onChange={set('validFrom')} error={errors.validFrom} testId="admin-coupon-from-input" />
          <Field label="사용 종료일 *" type="date" value={form.validTo} onChange={set('validTo')} error={errors.validTo} testId="admin-coupon-to-input" />
          <Field label="발급 후 사용 가능 일수" inputMode="numeric" value={form.validDays} onChange={set('validDays', true)} error={errors.validDays} hint="비우면 종료일까지" testId="admin-coupon-days-input" />
          <div className={`field ${errors.issueType ? 'has-error' : ''}`}>
            <label htmlFor="cf-issue">발급 방식 *</label>
            <select id="cf-issue" value={form.issueType} onChange={set('issueType')} data-testid="admin-coupon-issue-type-select">
              {Object.entries(ISSUE_TYPE_LABEL).map(([k, v]) => (
                <option key={k} value={k}>
                  {v}
                </option>
              ))}
            </select>
          </div>
          {form.issueType === 'CODE' && (
            <Field label="쿠폰 코드 * (영문 대문자·숫자)" value={form.code} onChange={(e) => setForm({ ...form, code: e.target.value.toUpperCase() })} error={errors.code} maxLength={20} testId="admin-coupon-code-input" />
          )}
          <Field label="발급 수량" inputMode="numeric" value={form.totalQuantity} onChange={set('totalQuantity', true)} error={errors.totalQuantity} hint="비우면 무제한" testId="admin-coupon-quantity-input" />
        </div>
        <p className="muted" style={{ fontSize: 13 }}>
          발급된 뒤에는 할인 조건을 바꿀 수 없습니다. 이름과 사용 상태만 변경할 수 있습니다.
        </p>
        <div className="modal__actions">
          <button type="button" className="btn btn--secondary btn--sm" onClick={onClose}>
            취소
          </button>
          <button type="submit" className="btn btn--primary btn--sm" disabled={create.isPending} data-testid="admin-coupon-submit-btn">
            생성
          </button>
        </div>
      </form>
    </Modal>
  );
}

const STATUS_LABEL: Record<string, string> = { ACTIVE: '정상', SUSPENDED: '정지', WITHDRAWN: '탈퇴' };

/** CPN-002 지급: 회원 이름·아이디로 검색해 선택하거나 전체 회원에게 지급 */
function IssueForm({ coupon, onClose }: { coupon: Coupon; onClose: () => void }) {
  const qc = useQueryClient();
  const toast = useToast();
  const [mode, setMode] = useState<'pick' | 'all'>('pick');
  const [input, setInput] = useState('');
  const [search, setSearch] = useState({ keyword: '', page: 0 });
  const [selected, setSelected] = useState<Map<number, AdminMemberRow>>(new Map());
  const [error, setError] = useState('');

  const members = useQuery({
    queryKey: ['admin', 'members', 'coupon-pick', search],
    queryFn: () => adminApi.members({ keyword: search.keyword || undefined, page: search.page }),
    enabled: mode === 'pick',
    placeholderData: keepPreviousData,
  });

  const toggle = (m: AdminMemberRow) => {
    setError('');
    setSelected((prev) => {
      const next = new Map(prev);
      if (next.has(m.memberId)) next.delete(m.memberId);
      else next.set(m.memberId, m);
      return next;
    });
  };

  const issue = useMutation({
    mutationFn: () => adminApi.issueCoupon(coupon.couponId, mode === 'all' ? { all: true } : { memberIds: [...selected.keys()] }),
    onSuccess: (r) => {
      qc.invalidateQueries({ queryKey: ['admin', 'coupons'] });
      toast(`${r.issued}명에게 지급했습니다.${r.skipped ? ` (이미 받았거나 대상이 아닌 ${r.skipped}명 제외)` : ''}`);
      onClose();
    },
    onError: (e) => setError(errorMessage(e)),
  });

  const submit = (e: FormEvent) => {
    e.preventDefault();
    setError('');
    if (mode === 'pick' && selected.size === 0) {
      setError('쿠폰을 지급할 회원을 선택해 주세요.');
      return;
    }
    issue.mutate();
  };

  const runSearch = () => setSearch({ keyword: input.trim(), page: 0 });

  return (
    <Modal title={`쿠폰 지급 · ${coupon.name}`} onClose={onClose} testId="admin-coupon-issue-modal" wide>
      <form onSubmit={submit} noValidate>
        <fieldset className="issue-mode">
          <legend className="sr-only">지급 대상</legend>
          <label className="check">
            <input type="radio" name="issue-mode" checked={mode === 'pick'} onChange={() => setMode('pick')} data-testid="admin-coupon-issue-mode-pick" /> 회원 선택
          </label>
          <label className="check">
            <input type="radio" name="issue-mode" checked={mode === 'all'} onChange={() => setMode('all')} data-testid="admin-coupon-issue-mode-all" /> 전체 회원 (정상 상태 일반 회원)
          </label>
        </fieldset>

        {mode === 'pick' && (
          <>
            <div className="member-pick__search">
              <input
                type="search"
                aria-label="회원 검색"
                placeholder="이름 또는 아이디"
                value={input}
                onChange={(e) => setInput(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter') {
                    e.preventDefault(); // 검색만 하고 지급은 하지 않는다
                    runSearch();
                  }
                }}
                data-testid="admin-coupon-member-search-input"
              />
              <button type="button" className="btn btn--secondary btn--sm" onClick={runSearch} data-testid="admin-coupon-member-search-btn">
                검색
              </button>
            </div>

            {selected.size > 0 && (
              <div className="member-pick__chips" data-testid="admin-coupon-selected">
                {[...selected.values()].map((m) => (
                  <button type="button" key={m.memberId} className="chip" onClick={() => toggle(m)} aria-label={`${m.name} 선택 해제`} data-testid="admin-coupon-selected-chip">
                    {m.name}({m.loginId}) ✕
                  </button>
                ))}
              </div>
            )}

            <div className="member-pick__list">
              {members.isLoading && <PageLoading />}
              {members.data?.content.length === 0 && <p className="muted member-pick__empty">검색 결과가 없습니다.</p>}
              {!!members.data?.content.length && (
                <table className="table">
                  <thead>
                    <tr>
                      <th style={{ width: 40 }} />
                      <th>이름</th>
                      <th>아이디</th>
                      <th>상태</th>
                    </tr>
                  </thead>
                  <tbody>
                    {members.data.content.map((m) => {
                      const eligible = m.role === 'USER' && m.status === 'ACTIVE';
                      return (
                        <tr key={m.memberId} className={eligible ? '' : 'is-disabled'} data-testid="admin-coupon-member-row" data-member-id={m.memberId}>
                          <td>
                            <input
                              type="checkbox"
                              aria-label={`${m.name}(${m.loginId}) 선택`}
                              checked={selected.has(m.memberId)}
                              disabled={!eligible}
                              onChange={() => toggle(m)}
                              data-testid="admin-coupon-member-check"
                            />
                          </td>
                          <td>{m.name}</td>
                          <td className="muted">{m.loginId}</td>
                          <td className="muted">{m.role === 'ADMIN' ? '관리자' : STATUS_LABEL[m.status] ?? m.status}</td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              )}
            </div>
            {members.data && members.data.page.totalPages > 1 && (
              <Pagination page={members.data.page.number} totalPages={members.data.page.totalPages} onChange={(p) => setSearch({ ...search, page: p })} testId="admin-coupon-member-pagination" />
            )}
            <p className="muted" style={{ fontSize: 13 }}>
              정지·탈퇴 회원과 관리자는 지급 대상이 아닙니다. 다른 이름으로 검색해도 선택한 회원은 유지됩니다.
            </p>
          </>
        )}

        {coupon.totalQuantity && (
          <p className="muted" style={{ fontSize: 13 }}>
            남은 수량 {(coupon.totalQuantity - coupon.issuedCount).toLocaleString()}장
          </p>
        )}
        {error && (
          <p className="form-error" role="alert" data-testid="admin-coupon-issue-error">
            {error}
          </p>
        )}
        <div className="modal__actions">
          <button type="button" className="btn btn--secondary btn--sm" onClick={onClose}>
            취소
          </button>
          <button type="submit" className="btn btn--primary btn--sm" disabled={issue.isPending} data-testid="admin-coupon-issue-submit-btn">
            {mode === 'pick' ? `${selected.size}명에게 지급` : '전체 지급'}
          </button>
        </div>
      </form>
    </Modal>
  );
}

export default function AdminCouponsPage() {
  const qc = useQueryClient();
  const toast = useToast();
  const [query, setQuery] = useState<{ status?: CouponStatus; page: number }>({ page: 0 });
  const [formOpen, setFormOpen] = useState(false);
  const [issueTarget, setIssueTarget] = useState<Coupon>();
  const { data, isLoading, isError, error, refetch } = useQuery({ queryKey: ['admin', 'coupons', query], queryFn: () => adminApi.coupons(query), placeholderData: keepPreviousData });

  const setStatus = useMutation({
    mutationFn: ({ id, status }: { id: number; status: CouponStatus }) => adminApi.updateCoupon(id, { status }),
    onSuccess: (c) => {
      qc.invalidateQueries({ queryKey: ['admin', 'coupons'] });
      toast(c.status === 'STOPPED' ? '쿠폰 사용을 중지했습니다.' : '쿠폰 사용을 재개했습니다.');
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });

  return (
    <div>
      <div className="admin-head">
        <div>
          <h1>쿠폰 관리</h1>
          <p>쿠폰은 결제 성공 시 사용 처리되고, 결제된 주문이 취소·환불되면 복구됩니다.</p>
        </div>
        <button type="button" className="btn btn--accent btn--sm" onClick={() => setFormOpen(true)} data-testid="admin-coupon-create-btn">
          + 쿠폰 생성
        </button>
      </div>

      <div className="toolbar-card">
        <select aria-label="쿠폰 상태" value={query.status ?? ''} onChange={(e) => setQuery({ status: (e.target.value || undefined) as CouponStatus | undefined, page: 0 })} data-testid="admin-coupon-status-filter">
          <option value="">전체 상태</option>
          <option value="ACTIVE">사용 중</option>
          <option value="STOPPED">중지</option>
        </select>
        <span className="spacer" />
        <span className="muted">총 {(data?.page.totalElements ?? 0).toLocaleString()}개</span>
      </div>

      <div className="card" style={{ padding: 0 }}>
        {isLoading && <PageLoading />}
        {isError && <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />}
        {data?.content.length === 0 && <EmptyState title="쿠폰이 없습니다" />}
        {!!data?.content.length && (
          <div className="table-wrap">
            <table className="table" data-testid="admin-coupon-table">
              <thead>
                <tr>
                  <th>쿠폰</th>
                  <th>혜택 · 조건</th>
                  <th>발급 방식</th>
                  <th>사용 기간</th>
                  <th className="num">발급 / 사용</th>
                  <th className="num">할인 총액</th>
                  <th>상태</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {data.content.map((c) => (
                  <tr key={c.couponId} data-testid="admin-coupon-row" data-coupon-id={c.couponId}>
                    <td>
                      <strong>{c.name}</strong>
                      {c.code && (
                        <div className="muted" style={{ fontSize: 12 }}>
                          코드 <code>{c.code}</code>
                        </div>
                      )}
                    </td>
                    <td>
                      {couponBenefit(c)}
                      <div className="muted" style={{ fontSize: 12 }}>
                        {couponCondition(c.minOrderAmount)}
                      </div>
                    </td>
                    <td>{ISSUE_TYPE_LABEL[c.issueType]}</td>
                    <td className="muted nowrap">
                      {formatDate(c.validFrom)} ~ {formatDate(c.validTo)}
                      {c.validDays && <div style={{ fontSize: 12 }}>발급 후 {c.validDays}일</div>}
                    </td>
                    <td className="num" data-testid="admin-coupon-counts">
                      {c.issuedCount.toLocaleString()}
                      {c.totalQuantity ? ` / ${c.totalQuantity.toLocaleString()}장` : '장'} · {c.usedCount.toLocaleString()}
                    </td>
                    <td className="num">{won(c.discountTotal)}</td>
                    <td>{c.status === 'ACTIVE' ? <span className="badge badge--success">사용 중</span> : <span className="badge badge--gray">중지</span>}</td>
                    <td className="nowrap">
                      <button type="button" className="btn btn--secondary btn--xs" disabled={c.status !== 'ACTIVE'} onClick={() => setIssueTarget(c)} data-testid="admin-coupon-issue-btn">
                        지급
                      </button>{' '}
                      <button
                        type="button"
                        className="btn btn--secondary btn--xs"
                        disabled={setStatus.isPending}
                        onClick={() => setStatus.mutate({ id: c.couponId, status: c.status === 'ACTIVE' ? 'STOPPED' : 'ACTIVE' })}
                        data-testid="admin-coupon-toggle-btn"
                      >
                        {c.status === 'ACTIVE' ? '중지' : '재개'}
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
      {data && <Pagination page={data.page.number} totalPages={data.page.totalPages} onChange={(p) => setQuery({ ...query, page: p })} />}

      {formOpen && <CouponForm onClose={() => setFormOpen(false)} />}
      {issueTarget && <IssueForm coupon={issueTarget} onClose={() => setIssueTarget(undefined)} />}
    </div>
  );
}
