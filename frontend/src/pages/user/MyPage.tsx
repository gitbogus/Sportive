// U-006 마이페이지 — 주문 내역 · 쿠폰함 · 적립금 · 찜한 상품 · 최근 본 상품 · 배송지 관리 · 리뷰 관리 · 회원정보
import { type FormEvent, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { authApi, couponApi, type MyReview, orderApi, pointApi, reviewApi } from '../../api';
import { qk } from '../../hooks/queries';
import { useAuth } from '../../hooks/useAuth';
import { useToast } from '../../hooks/useToast';
import { EmptyState, ErrorState, Field, PageLoading, Pagination, Stars, StatusBadge } from '../../components/ui';
import { PointHistoryTable } from '../../components/PointHistoryTable';
import { ReviewModal } from '../../components/ReviewModal';
import { AddressesPanel } from './mypage/AddressesPanel';
import { WishlistPanel } from './mypage/WishlistPanel';
import { RecentlyViewedPanel } from '../../components/RecentlyViewed';
import { errorMessage, isApiError } from '../../api/client';
import { couponBenefit, couponCondition, formatDate, MEMBER_COUPON_STATUS_LABEL, ORDER_STATUS_LABEL, won } from '../../utils/format';
import { validators } from '../../utils/rules';
import type { MemberCouponStatus, OrderStatus } from '../../types';

type Tab = 'orders' | 'coupons' | 'points' | 'wishlist' | 'recent' | 'addresses' | 'reviews' | 'profile';
const TABS: { key: Tab; label: string }[] = [
  { key: 'orders', label: '주문 내역' },
  { key: 'coupons', label: '쿠폰함' },
  { key: 'points', label: '적립금' },
  { key: 'wishlist', label: '찜한 상품' },
  { key: 'recent', label: '최근 본 상품' },
  { key: 'addresses', label: '배송지 관리' },
  { key: 'reviews', label: '리뷰 관리' },
  { key: 'profile', label: '회원정보' },
];

function OrdersPanel() {
  const [status, setStatus] = useState<OrderStatus | ''>('');
  const [months, setMonths] = useState(6);
  const params = { status: status || undefined, months };
  const { data, isLoading, isError, error, refetch } = useQuery({ queryKey: [...qk.orders, params], queryFn: () => orderApi.list(params) });

  return (
    <section aria-labelledby="orders-title">
      <h2 id="orders-title" className="panel-title">
        주문 내역
      </h2>
      <div className="filter-bar">
        <label className="sr-only" htmlFor="order-period">
          조회 기간
        </label>
        <select id="order-period" value={months} onChange={(e) => setMonths(Number(e.target.value))} data-testid="mypage-order-period-select">
          <option value={1}>최근 1개월</option>
          <option value={3}>최근 3개월</option>
          <option value={6}>최근 6개월</option>
          <option value={12}>최근 1년</option>
        </select>
        <label className="sr-only" htmlFor="order-status">
          주문 상태
        </label>
        <select id="order-status" value={status} onChange={(e) => setStatus(e.target.value as OrderStatus | '')} data-testid="mypage-order-status-select">
          <option value="">전체 상태</option>
          {Object.entries(ORDER_STATUS_LABEL).map(([k, v]) => (
            <option key={k} value={k}>
              {v}
            </option>
          ))}
        </select>
      </div>
      {isLoading && <PageLoading />}
      {isError && <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />}
      {data && data.length === 0 && (
        <EmptyState
          testId="mypage-orders-empty"
          title="주문 내역이 없습니다"
          action={
            <Link to="/products" className="btn btn--primary btn--sm">
              쇼핑하러 가기
            </Link>
          }
        />
      )}
      {data?.map((o) => (
        <article key={o.orderNo} className="order-card" data-testid="mypage-order-card" data-order-no={o.orderNo}>
          <div className="order-card__head">
            <div>
              <span className="order-card__no">{o.orderNo}</span>
              <span className="order-card__date">{formatDate(o.orderedAt)}</span>
            </div>
            <StatusBadge status={o.status} />
          </div>
          <div className="order-card__body">
            <p className="order-card__items" style={{ margin: 0 }}>
              {o.items[0].productName}
              {o.items.length > 1 && ` 외 ${o.items.length - 1}건`} · <strong>{won(o.totalAmount)}</strong>
            </p>
            <Link to={`/mypage/orders/${o.orderNo}`} className="btn btn--secondary btn--xs" data-testid="mypage-order-detail-link">
              상세 보기
            </Link>
          </div>
        </article>
      ))}
    </section>
  );
}

// CPN-003 쿠폰 코드 등록 · CPN-005 내 쿠폰함
function CouponsPanel() {
  const qc = useQueryClient();
  const toast = useToast();
  const [status, setStatus] = useState<MemberCouponStatus>('AVAILABLE');
  const [code, setCode] = useState('');
  const [codeError, setCodeError] = useState('');
  const { data, isLoading, isError, error, refetch } = useQuery({ queryKey: ['coupons', 'mine'], queryFn: () => couponApi.mine() });

  const claim = useMutation({
    mutationFn: () => couponApi.claim(code.trim()),
    onSuccess: (c) => {
      setCode('');
      setCodeError('');
      setStatus('AVAILABLE');
      qc.invalidateQueries({ queryKey: ['coupons'] });
      toast(`'${c.name}' 쿠폰이 등록되었습니다.`);
    },
    onError: (e) => setCodeError(errorMessage(e)),
  });

  const counts = { AVAILABLE: 0, USED: 0, EXPIRED: 0 } as Record<MemberCouponStatus, number>;
  data?.forEach((c) => (counts[c.status] += 1));
  const list = data?.filter((c) => c.status === status) ?? [];

  return (
    <section aria-labelledby="coupons-title">
      <h2 id="coupons-title" className="panel-title">
        쿠폰함
      </h2>
      <form
        className="coupon-claim"
        onSubmit={(e) => {
          e.preventDefault();
          if (!code.trim()) {
            setCodeError('쿠폰 코드를 입력해 주세요.');
            return;
          }
          claim.mutate();
        }}
        noValidate
      >
        <label className="sr-only" htmlFor="coupon-code">
          쿠폰 코드
        </label>
        <input
          id="coupon-code"
          className="input"
          placeholder="쿠폰 코드 입력"
          value={code}
          maxLength={20}
          onChange={(e) => setCode(e.target.value)}
          aria-invalid={!!codeError}
          aria-describedby={codeError ? 'coupon-code-error' : undefined}
          data-testid="mypage-coupon-code-input"
        />
        <button type="submit" className="btn btn--primary btn--sm" disabled={claim.isPending} data-testid="mypage-coupon-claim-btn">
          등록
        </button>
      </form>
      {codeError && (
        <p id="coupon-code-error" className="field__error" role="alert" style={{ marginTop: -8, marginBottom: 16 }} data-testid="mypage-coupon-code-error">
          {codeError}
        </p>
      )}
      <div className="tabs" role="tablist" aria-label="쿠폰 상태" style={{ marginBottom: 16 }}>
        {(Object.keys(MEMBER_COUPON_STATUS_LABEL) as MemberCouponStatus[]).map((k) => (
          <button key={k} type="button" role="tab" aria-selected={status === k} onClick={() => setStatus(k)} data-testid={`mypage-coupon-filter-${k}`}>
            {MEMBER_COUPON_STATUS_LABEL[k]} {counts[k]}
          </button>
        ))}
      </div>
      {isLoading && <PageLoading />}
      {isError && <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />}
      {data && list.length === 0 && <EmptyState testId="mypage-coupons-empty" title={`${MEMBER_COUPON_STATUS_LABEL[status]} 쿠폰이 없습니다`} />}
      <div className="coupon-list">
        {list.map((c) => (
          <article key={c.memberCouponId} className="coupon-card" data-status={c.status} data-testid="mypage-coupon-card" data-member-coupon-id={c.memberCouponId}>
            {c.status === 'AVAILABLE' && c.expiringSoon && <span className="badge badge--error">곧 만료</span>}
            {c.status !== 'AVAILABLE' && <span className="badge badge--gray">{MEMBER_COUPON_STATUS_LABEL[c.status]}</span>}
            <p className="coupon-card__benefit" data-testid="mypage-coupon-benefit">
              {couponBenefit(c)}
            </p>
            <p className="coupon-card__name" data-testid="mypage-coupon-name">
              {c.name}
            </p>
            <p className="coupon-card__meta">{couponCondition(c.minOrderAmount)}</p>
            <p className="coupon-card__meta">{formatDate(c.expiresAt)}까지</p>
            {c.usedOrderNo && (
              <p className="coupon-card__meta">
                사용 주문 <Link to={`/mypage/orders/${c.usedOrderNo}`}>{c.usedOrderNo}</Link>
              </p>
            )}
          </article>
        ))}
      </div>
    </section>
  );
}

// PNT-009 내 적립금: 잔액, 30일 이내 소멸 예정, 적립 · 사용 · 복구 · 소멸 내역
function PointsPanel() {
  const [page, setPage] = useState(0);
  const summary = useQuery({ queryKey: ['points', 'me'], queryFn: pointApi.mine });
  const history = useQuery({ queryKey: ['points', 'history', page], queryFn: () => pointApi.history(page) });
  if (summary.isLoading) return <PageLoading />;
  if (summary.isError || !summary.data) return <ErrorState message={errorMessage(summary.error)} onRetry={() => summary.refetch()} />;
  const s = summary.data;
  return (
    <section aria-labelledby="points-title">
      <h2 id="points-title" className="panel-title">
        적립금
      </h2>
      <div className="point-summary">
        <div className="point-summary__card">
          <p>사용 가능 적립금</p>
          <strong data-testid="mypage-point-balance">{won(s.balance)}</strong>
        </div>
        <div className="point-summary__card">
          <p>30일 이내 소멸 예정</p>
          <strong data-testid="mypage-point-expiring">{won(s.expiringSoon)}</strong>
        </div>
      </div>
      <ul className="point-rules">
        <li>구매 확정 시 결제 상품 금액(쿠폰 · 적립금 사용분 제외)의 1%, 리뷰 작성 시 500원이 적립됩니다.</li>
        <li>{won(s.minUsableBalance)} 이상 보유하면 주문서에서 {won(s.useUnit)} 단위로 사용할 수 있습니다.</li>
        <li>적립금은 적립일로부터 1년간 사용할 수 있고, 먼저 만료되는 적립금부터 사용됩니다.</li>
      </ul>
      {history.isLoading && <PageLoading />}
      {history.isError && <ErrorState message={errorMessage(history.error)} onRetry={() => history.refetch()} />}
      {history.data && history.data.content.length === 0 && <EmptyState testId="mypage-points-empty" title="적립금 내역이 없습니다" />}
      {history.data && history.data.content.length > 0 && (
        <>
          <PointHistoryTable rows={history.data.content} linkOrders testId="mypage-point-history" />
          <Pagination page={history.data.page.number} totalPages={history.data.page.totalPages} onChange={setPage} testId="mypage-point-pagination" />
        </>
      )}
    </section>
  );
}

function ReviewsPanel() {
  const qc = useQueryClient();
  const toast = useToast();
  const [editing, setEditing] = useState<MyReview>();
  const reviews = useQuery({ queryKey: ['my-reviews'], queryFn: reviewApi.mine });
  const reviewable = useQuery({ queryKey: [...qk.orders, { status: 'CONFIRMED' }], queryFn: () => orderApi.list({ status: 'CONFIRMED' }) });
  const pendingItems = reviewable.data?.flatMap((o) => o.items.filter((i) => !i.reviewed).map((i) => ({ ...i, orderNo: o.orderNo }))) ?? [];

  const update = useMutation({
    mutationFn: ({ rating, content }: { rating: number; content: string }) => reviewApi.update(editing!.reviewId, rating, content),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['my-reviews'] });
      qc.invalidateQueries({ queryKey: ['reviews'] });
      setEditing(undefined);
      toast('리뷰가 수정되었습니다.');
    },
  });
  const remove = useMutation({
    mutationFn: (id: number) => reviewApi.remove(id),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['my-reviews'] });
      qc.invalidateQueries({ queryKey: qk.orders });
      qc.invalidateQueries({ queryKey: ['reviews'] });
      toast('리뷰가 삭제되었습니다.');
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });

  return (
    <section>
      <h2 className="panel-title">리뷰 관리</h2>
      <h3 style={{ fontSize: 16, margin: '0 0 12px' }}>작성 가능한 리뷰 ({pendingItems.length})</h3>
      {pendingItems.length === 0 ? (
        <p className="muted" style={{ marginBottom: 32 }}>
          구매 확정된 상품 중 리뷰를 작성할 상품이 없습니다.
        </p>
      ) : (
        <ul className="order-lines" style={{ marginBottom: 32 }}>
          {pendingItems.map((i) => (
            <li key={i.orderItemId} className="order-card" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }} data-testid="mypage-reviewable-item">
              <div>
                <strong>{i.productName}</strong>
                <div className="muted" style={{ fontSize: 13 }}>
                  {i.optionName} · {i.orderNo}
                </div>
              </div>
              <Link to={`/mypage/orders/${i.orderNo}`} className="btn btn--accent btn--xs">
                리뷰 작성
              </Link>
            </li>
          ))}
        </ul>
      )}

      <h3 style={{ fontSize: 16, margin: '0 0 12px' }}>작성한 리뷰</h3>
      {reviews.isLoading && <PageLoading />}
      {reviews.data?.length === 0 && <EmptyState title="작성한 리뷰가 없습니다" />}
      <ul className="review-list">
        {reviews.data?.map((r) => (
          <li key={r.reviewId} className="review-item" data-testid="mypage-review-item">
            <div className="review-item__meta">
              <Link to={`/products/${r.productId}`} style={{ fontWeight: 700, color: 'var(--black)' }}>
                {r.productName}
              </Link>
              <Stars rating={r.rating} />
              <span>{formatDate(r.createdAt)}</span>
              {r.isHidden && <span className="badge badge--error">관리자 숨김</span>}
            </div>
            <p>{r.content}</p>
            <div style={{ display: 'flex', gap: 12, marginTop: 8 }}>
              <button type="button" className="link-btn" onClick={() => setEditing(r)}>
                수정
              </button>
              <button type="button" className="link-btn" onClick={() => window.confirm('리뷰를 삭제할까요?') && remove.mutate(r.reviewId)}>
                삭제
              </button>
            </div>
          </li>
        ))}
      </ul>
      {editing && (
        <ReviewModal
          title="리뷰 수정"
          initial={editing}
          pending={update.isPending}
          serverError={update.error ? errorMessage(update.error) : undefined}
          onSubmit={(rating, content) => update.mutate({ rating, content })}
          onClose={() => {
            setEditing(undefined);
            update.reset();
          }}
        />
      )}
    </section>
  );
}

function ProfilePanel() {
  const { member, setMember, logout, logoutAll } = useAuth();
  const toast = useToast();
  const navigate = useNavigate();
  const address = useQuery({ queryKey: ['my-address'], queryFn: authApi.myAddress });
  const [form, setForm] = useState<{ name: string; phone: string; zipcode: string; address1: string; address2: string } | null>(null);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [pw, setPw] = useState({ current: '', next: '', confirm: '' });
  const [pwErrors, setPwErrors] = useState<Record<string, string>>({});

  const values = form ?? {
    name: member?.name ?? '',
    phone: member?.phone ?? '',
    zipcode: address.data?.zipcode ?? '',
    address1: address.data?.address1 ?? '',
    address2: address.data?.address2 ?? '',
  };
  const set = (k: keyof typeof values) => (e: { target: { value: string } }) => setForm({ ...values, [k]: e.target.value });

  const save = useMutation({
    mutationFn: () =>
      authApi.updateMe({
        name: values.name,
        phone: values.phone,
        address: values.address1 ? { recipient: values.name, phone: values.phone, zipcode: values.zipcode, address1: values.address1, address2: values.address2 } : undefined,
      }),
    onSuccess: (m) => {
      setMember(m);
      toast('회원정보가 수정되었습니다.');
    },
    onError: (e) => (isApiError(e) && e.errors ? setErrors(Object.fromEntries(e.errors.map((x) => [x.field, x.reason]))) : toast(errorMessage(e), 'error')),
  });
  const changePw = useMutation({
    mutationFn: () => authApi.changePassword(pw.current, pw.next),
    // 비밀번호를 바꾸면 모든 기기의 로그인 유지가 끊기므로 이 기기도 다시 로그인한다
    onSuccess: async () => {
      setPw({ current: '', next: '', confirm: '' });
      await logout();
      toast('비밀번호가 변경되었습니다. 새 비밀번호로 다시 로그인해 주세요.');
      navigate('/login');
    },
    onError: (e) => (isApiError(e) && e.errors ? setPwErrors(Object.fromEntries(e.errors.map((x) => [x.field, x.reason]))) : toast(errorMessage(e), 'error')),
  });
  const signOutAll = useMutation({
    mutationFn: logoutAll,
    onSuccess: () => {
      toast('모든 기기에서 로그아웃했습니다.');
      navigate('/login');
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });
  const withdraw = useMutation({
    mutationFn: authApi.withdraw,
    onSuccess: async () => {
      await logout();
      navigate('/');
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });

  const onSave = (e: FormEvent) => {
    e.preventDefault();
    const errs = Object.fromEntries(
      Object.entries({
        name: validators.name(values.name),
        phone: validators.phone(values.phone),
        zipcode: values.address1 && !/^\d{5}$/.test(values.zipcode) ? '우편번호 5자리를 입력해 주세요.' : '',
      }).filter(([, v]) => v),
    );
    setErrors(errs);
    if (!Object.keys(errs).length) save.mutate();
  };

  const onChangePw = (e: FormEvent) => {
    e.preventDefault();
    const errs = Object.fromEntries(
      Object.entries({
        current: pw.current ? '' : '현재 비밀번호를 입력해 주세요.',
        next: validators.password(pw.next),
        confirm: pw.next === pw.confirm ? '' : '새 비밀번호가 일치하지 않습니다.',
      }).filter(([, v]) => v),
    );
    setPwErrors(errs);
    if (!Object.keys(errs).length) changePw.mutate();
  };

  if (!member) return null;
  return (
    <section>
      <h2 className="panel-title">회원정보</h2>
      <table className="info-table">
        <tbody>
          <tr>
            <th>아이디</th>
            <td data-testid="mypage-login-id">{member.loginId}</td>
          </tr>
          <tr>
            <th>이메일</th>
            <td>{member.email}</td>
          </tr>
          <tr>
            <th>가입일</th>
            <td>{formatDate(member.createdAt)}</td>
          </tr>
        </tbody>
      </table>

      <form className="form-section" onSubmit={onSave} noValidate>
        <h2 style={{ marginBottom: 16 }}>정보 수정</h2>
        <div className="form-grid">
          <Field label="이름" value={values.name} onChange={set('name')} error={errors.name} testId="mypage-name-input" />
          <Field label="연락처" value={values.phone} onChange={set('phone')} error={errors.phone} testId="mypage-phone-input" />
          <Field label="기본 배송지 우편번호" value={values.zipcode} onChange={set('zipcode')} error={errors.zipcode} testId="mypage-zipcode-input" maxLength={5} />
          <div />
          <div className="span-2">
            <Field label="주소" value={values.address1} onChange={set('address1')} testId="mypage-address1-input" />
          </div>
          <div className="span-2">
            <Field label="상세 주소" value={values.address2} onChange={set('address2')} testId="mypage-address2-input" />
          </div>
        </div>
        <button type="submit" className="btn btn--primary btn--sm" disabled={save.isPending} data-testid="mypage-save-btn">
          저장
        </button>
      </form>

      <form className="form-section" onSubmit={onChangePw} noValidate>
        <h2 style={{ marginBottom: 16 }}>비밀번호 변경</h2>
        <div style={{ maxWidth: 400 }}>
          <Field label="현재 비밀번호" type="password" autoComplete="current-password" value={pw.current} onChange={(e) => setPw({ ...pw, current: e.target.value })} error={pwErrors.current} testId="mypage-current-password-input" />
          <Field label="새 비밀번호" type="password" autoComplete="new-password" value={pw.next} onChange={(e) => setPw({ ...pw, next: e.target.value })} error={pwErrors.next} testId="mypage-new-password-input" hint="8~20자, 영문·숫자·특수문자 각 1개 이상" />
          <Field label="새 비밀번호 확인" type="password" autoComplete="new-password" value={pw.confirm} onChange={(e) => setPw({ ...pw, confirm: e.target.value })} error={pwErrors.confirm} testId="mypage-confirm-password-input" />
        </div>
        <button type="submit" className="btn btn--primary btn--sm" disabled={changePw.isPending} data-testid="mypage-change-password-btn">
          비밀번호 변경
        </button>
      </form>

      <div className="form-section">
        <h2 style={{ marginBottom: 8 }}>로그인 기기 관리</h2>
        <p className="muted" style={{ margin: '0 0 12px' }}>
          다른 PC · 휴대폰에 로그인된 상태를 모두 끝냅니다. 이 기기도 로그아웃됩니다.
        </p>
        <button type="button" className="btn btn--secondary btn--sm" disabled={signOutAll.isPending} onClick={() => window.confirm('모든 기기에서 로그아웃할까요?') && signOutAll.mutate()} data-testid="mypage-logout-all-btn">
          모든 기기에서 로그아웃
        </button>
      </div>

      <div className="form-section">
        <h2 style={{ marginBottom: 8 }}>회원 탈퇴</h2>
        <p className="muted" style={{ margin: '0 0 12px' }}>
          진행 중인 주문이 있으면 탈퇴할 수 없습니다.
        </p>
        <button type="button" className="btn btn--danger btn--sm" disabled={withdraw.isPending} onClick={() => window.confirm('정말 탈퇴하시겠어요?') && withdraw.mutate()} data-testid="mypage-withdraw-btn">
          회원 탈퇴
        </button>
      </div>
    </section>
  );
}

export default function MyPage() {
  const { member } = useAuth();
  const [params, setParams] = useSearchParams();
  const tab = (TABS.find((t) => t.key === params.get('tab'))?.key ?? 'orders') as Tab;

  return (
    <div className="container" style={{ paddingTop: 32 }}>
      <div className="mypage">
        <aside className="side-menu">
          <div className="side-menu__profile">
            <strong>{member?.name}님</strong>
            <span>{member?.loginId}</span>
          </div>
          <ul>
            {TABS.map((t) => (
              <li key={t.key}>
                <button type="button" aria-current={tab === t.key} onClick={() => setParams({ tab: t.key })} data-testid={`mypage-tab-${t.key}`}>
                  {t.label}
                </button>
              </li>
            ))}
            <li>
              <Link to="/support?tab=inquiry" style={{ display: 'block', padding: '12px 14px', fontWeight: 600, color: 'var(--gray-700)' }}>
                1:1 문의
              </Link>
            </li>
          </ul>
        </aside>
        <div>
          {tab === 'orders' && <OrdersPanel />}
          {tab === 'coupons' && <CouponsPanel />}
          {tab === 'points' && <PointsPanel />}
          {tab === 'wishlist' && <WishlistPanel />}
          {tab === 'recent' && <RecentlyViewedPanel />}
          {tab === 'addresses' && <AddressesPanel />}
          {tab === 'reviews' && <ReviewsPanel />}
          {tab === 'profile' && <ProfilePanel />}
        </div>
      </div>
    </div>
  );
}
