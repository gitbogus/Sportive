// U-005 주문서 및 가상 결제
import { type ChangeEvent, type FormEvent, useEffect, useRef, useState } from 'react';
import { Navigate, useLocation, useNavigate } from 'react-router-dom';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { authApi, orderApi } from '../../api';
import { qk } from '../../hooks/queries';
import { useAuth } from '../../hooks/useAuth';
import { ProductImage } from '../../components/ProductCard';
import { ErrorState, Field, PageLoading, Spinner } from '../../components/ui';
import { errorMessage, isApiError } from '../../api/client';
import { COUPON_REASON_LABEL, couponBenefit, couponCondition, formatDate, won } from '../../utils/format';
import { formatPhone, onlyHangul, validators } from '../../utils/rules';
import type { OrderLineRequest } from '../../types';

interface CheckoutState {
  lines: OrderLineRequest[];
  fromCart: boolean;
}

const newKey = () => (crypto.randomUUID ? crypto.randomUUID() : `${Date.now()}-${Math.random().toString(16).slice(2)}`);

const FAIL_TEXT: Record<string, string> = {
  CARD_DECLINED: '카드 승인이 거절되었습니다.',
  OUT_OF_STOCK: '결제 시점에 재고가 부족합니다.',
  COUPON_UNAVAILABLE: '적용한 쿠폰을 더 이상 사용할 수 없습니다. 쿠폰을 다시 선택해 주세요.',
};

export default function CheckoutPage() {
  const location = useLocation();
  const state = location.state as CheckoutState | null;
  const { member } = useAuth();
  const navigate = useNavigate();
  const qc = useQueryClient();

  const [form, setForm] = useState({ ordererName: member?.name ?? '', ordererPhone: member?.phone ?? '', receiverName: '', receiverPhone: '', zipcode: '', address1: '', address2: '', cardNumber: '' });
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [orderNo, setOrderNo] = useState<string>();
  const [failure, setFailure] = useState<{ code: string; message: string }>();
  // 결제 화면 진입 시 멱등성 키 생성 — 같은 키로 재요청하면 서버는 처음 결과를 돌려준다 (PAY-006)
  const idemKey = useRef(newKey());

  const lines = state?.lines ?? [];
  // 선택한 쿠폰으로 금액을 다시 계산한다. 할인액은 서버 계산값만 쓴다 (BR-023)
  const [couponId, setCouponId] = useState<number>();
  const preview = useQuery({
    queryKey: ['order-preview', lines, couponId],
    queryFn: () => orderApi.preview(lines, couponId),
    enabled: lines.length > 0,
    placeholderData: keepPreviousData,
  });

  const loadAddress = useMutation({
    mutationFn: authApi.myAddress,
    onSuccess: (a) => {
      if (!a) {
        setErrors((e) => ({ ...e, address1: '저장된 기본 배송지가 없습니다.' }));
        return;
      }
      setForm((f) => ({ ...f, receiverName: onlyHangul(a.recipient), receiverPhone: formatPhone(a.phone), zipcode: a.zipcode, address1: a.address1, address2: a.address2 }));
      setErrors({});
    },
  });

  useEffect(() => {
    if (member) setForm((f) => ({ ...f, ordererName: f.ordererName || member.name, ordererPhone: f.ordererPhone || member.phone }));
  }, [member]);

  const payMutation = useMutation({
    mutationFn: async () => {
      let no = orderNo;
      if (!no) {
        const order = await orderApi.create({
          lines,
          fromCart: !!state?.fromCart,
          receiverName: form.receiverName,
          receiverPhone: form.receiverPhone,
          zipcode: form.zipcode,
          address1: form.address1,
          address2: form.address2,
          memberCouponId: preview.data?.memberCouponId,
        });
        no = order.orderNo;
        setOrderNo(no);
      }
      const payment = await orderApi.pay(no, form.cardNumber, idemKey.current);
      return payment;
    },
    onSuccess: (payment) => {
      qc.invalidateQueries({ queryKey: qk.cart });
      qc.invalidateQueries({ queryKey: qk.orders });
      qc.invalidateQueries({ queryKey: ['products'] });
      qc.invalidateQueries({ queryKey: ['product'] });
      navigate(`/orders/${payment.orderNo}/complete`, { replace: true, state: { payment } });
    },
    onError: (e) => {
      if (isApiError(e) && (e.code === 'COUPON_UNAVAILABLE' || e.code === 'COUPON_MIN_ORDER' || e.code === 'COUPON_NOT_FOUND')) {
        // 쿠폰 문제: 이 주문은 그대로 결제할 수 없으므로 쿠폰을 다시 골라 새 주문으로 진행한다
        setOrderNo(undefined);
        setCouponId(undefined);
        idemKey.current = newKey();
        qc.invalidateQueries({ queryKey: ['order-preview'] });
        setFailure({ code: e.code, message: e.message });
      } else if (isApiError(e) && (e.code === 'CARD_DECLINED' || e.code === 'OUT_OF_STOCK')) {
        setFailure({ code: e.code, message: e.message });
      } else if (isApiError(e) && e.errors?.length) {
        setErrors(Object.fromEntries(e.errors.map((x) => [x.field, x.reason])));
      } else {
        setFailure({ code: isApiError(e) ? e.code : 'ERROR', message: errorMessage(e) });
      }
    },
  });

  if (!lines.length) return <Navigate to="/cart" replace />;
  if (preview.isLoading) return <PageLoading />;
  if (preview.isError || !preview.data)
    return (
      <div className="container" style={{ paddingTop: 40 }}>
        <ErrorState message={errorMessage(preview.error)} onRetry={() => preview.refetch()} />
      </div>
    );

  const { items, itemsAmount, shippingFee, couponDiscount, totalAmount, coupons } = preview.data;
  const usableCount = coupons.filter((c) => c.usable).length;
  const unavailable = items.filter((i) => !i.available);
  const locked = !!orderNo;
  const set = (k: keyof typeof form) => (e: ChangeEvent<HTMLInputElement>) => {
    const raw = e.target.value;
    const v =
      k === 'cardNumber'
        ? raw.replace(/\D/g, '').slice(0, 4)
        : k === 'ordererPhone' || k === 'receiverPhone'
          ? formatPhone(raw)
          : k === 'receiverName'
            ? onlyHangul(raw)
            : raw;
    setForm((f) => ({ ...f, [k]: v }));
  };

  const validate = () => {
    const errs: Record<string, string> = {
      ordererName: validators.name(form.ordererName),
      ordererPhone: validators.phone(form.ordererPhone),
      receiverName: validators.koreanName(form.receiverName),
      receiverPhone: validators.phone(form.receiverPhone),
      zipcode: /^\d{5}$/.test(form.zipcode) ? '' : '우편번호 5자리를 입력해 주세요.',
      address1: validators.required('주소')(form.address1),
      cardNumber: /^\d{4}$/.test(form.cardNumber) ? '' : '테스트 카드번호 4자리를 입력해 주세요.',
    };
    const filtered = Object.fromEntries(Object.entries(errs).filter(([, v]) => v));
    setErrors(filtered);
    return Object.keys(filtered).length === 0;
  };

  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (payMutation.isPending) return;
    setFailure(undefined);
    if (!validate()) return;
    payMutation.mutate();
  };

  const retry = () => {
    idemKey.current = newKey(); // 다시 결제는 새로운 결제 시도
    setFailure(undefined);
    setForm((f) => ({ ...f, cardNumber: '' }));
  };

  return (
    <div className="container">
      <div className="page-head">
        <h1>주문서 작성</h1>
      </div>

      <form className="two-col" onSubmit={onSubmit} noValidate>
        <div>
          <section className="form-section" aria-labelledby="sec-items">
            <h2 id="sec-items" style={{ marginBottom: 8 }}>
              주문 상품 ({items.length})
            </h2>
            <ul className="order-lines">
              {items.map((it) => (
                <li key={it.optionId} className="order-line" data-testid="checkout-item">
                  <ProductImage productId={it.productId} categoryId={it.categoryId} color={it.color} artIndex={it.artIndex} brand={it.brand} name={it.productName} />
                  <div>
                    <p style={{ fontWeight: 700 }}>{it.productName}</p>
                    <p className="order-line__opt">
                      {it.optionName} · {it.quantity}개
                    </p>
                    {!it.available && <span className="badge badge--error">{it.unavailableReason} · 주문 불가</span>}
                  </div>
                  <strong>{won(it.unitPrice * it.quantity)}</strong>
                </li>
              ))}
            </ul>
          </section>

          <section className="form-section" aria-labelledby="sec-orderer">
            <div className="form-section__head">
              <h2 id="sec-orderer">주문자</h2>
            </div>
            <div className="form-grid">
              <Field label="이름" value={form.ordererName} onChange={set('ordererName')} error={errors.ordererName} testId="checkout-orderer-name-input" disabled={locked} />
              <Field label="연락처" placeholder="010-0000-0000" inputMode="numeric" maxLength={13} value={form.ordererPhone} onChange={set('ordererPhone')} error={errors.ordererPhone} testId="checkout-orderer-phone-input" disabled={locked} />
            </div>
          </section>

          <section className="form-section" aria-labelledby="sec-ship">
            <div className="form-section__head">
              <h2 id="sec-ship">배송지</h2>
              <button type="button" className="btn btn--secondary btn--xs" onClick={() => loadAddress.mutate()} disabled={locked || loadAddress.isPending} data-testid="checkout-load-address-btn">
                기본 배송지 불러오기
              </button>
            </div>
            <div className="form-grid">
              <Field label="받는 분" placeholder="한글만 입력" maxLength={20} value={form.receiverName} onChange={set('receiverName')} error={errors.receiverName} testId="checkout-receiver-name-input" disabled={locked} />
              <Field label="연락처" placeholder="010-0000-0000" inputMode="numeric" maxLength={13} value={form.receiverPhone} onChange={set('receiverPhone')} error={errors.receiverPhone} testId="checkout-receiver-phone-input" disabled={locked} />
              <Field label="우편번호" inputMode="numeric" maxLength={5} value={form.zipcode} onChange={set('zipcode')} error={errors.zipcode} testId="checkout-zipcode-input" disabled={locked} />
              <div />
              <div className="span-2">
                <Field label="주소" value={form.address1} onChange={set('address1')} error={errors.address1} testId="checkout-address1-input" disabled={locked} />
              </div>
              <div className="span-2">
                <Field label="상세 주소" value={form.address2} onChange={set('address2')} testId="checkout-address2-input" disabled={locked} />
              </div>
            </div>
          </section>

          <section className="form-section" aria-labelledby="sec-coupon">
            <div className="form-section__head">
              <h2 id="sec-coupon">쿠폰</h2>
              <span className="muted" data-testid="checkout-coupon-count">
                사용 가능 {usableCount}장 / 보유 {coupons.length}장
              </span>
            </div>
            <label className="sr-only" htmlFor="checkout-coupon">
              쿠폰 선택
            </label>
            <select
              id="checkout-coupon"
              className="input"
              value={couponId ?? ''}
              onChange={(e) => setCouponId(e.target.value ? Number(e.target.value) : undefined)}
              disabled={locked || coupons.length === 0}
              data-testid="checkout-coupon-select"
            >
              <option value="">{coupons.length ? '쿠폰을 선택하세요' : '보유한 쿠폰이 없습니다'}</option>
              {coupons.map((c) => (
                <option key={c.memberCouponId} value={c.memberCouponId} disabled={!c.usable}>
                  {c.name} · {c.usable ? `-${won(c.discount)}` : `사용 불가: ${COUPON_REASON_LABEL[c.reason!]}`}
                </option>
              ))}
            </select>
            {couponId && (
              <p className="muted" style={{ fontSize: 13, marginTop: 8 }} data-testid="checkout-coupon-info">
                {(() => {
                  const c = coupons.find((x) => x.memberCouponId === couponId);
                  return c ? `${couponBenefit(c)} · ${couponCondition(c.minOrderAmount)} · ${formatDate(c.expiresAt)}까지` : '';
                })()}
              </p>
            )}
          </section>

          <section className="form-section" aria-labelledby="sec-pay">
            <div className="form-section__head">
              <h2 id="sec-pay">결제 수단 · 가상 카드</h2>
            </div>
            <div className="test-cards" data-testid="checkout-test-card-guide">
              실제 카드 정보는 받지 않습니다. 테스트 카드번호 4자리를 입력하세요.
              <br />
              <code>1111</code> 결제 성공 · <code>2222</code> 결제 실패 · <code>3333</code> 5초 지연 후 성공
            </div>
            <div style={{ maxWidth: 240 }}>
              <Field label="테스트 카드번호" inputMode="numeric" autoComplete="off" placeholder="4자리" value={form.cardNumber} onChange={set('cardNumber')} error={errors.cardNumber} testId="checkout-card-number-input" />
            </div>
          </section>
        </div>

        <aside className="summary" aria-label="결제 정보">
          <h2>결제 정보</h2>
          <dl>
            <div className="summary__row">
              <dt>상품 금액</dt>
              <dd data-testid="checkout-items-amount">{won(itemsAmount)}</dd>
            </div>
            <div className="summary__row">
              <dt>배송비</dt>
              <dd data-testid="checkout-shipping-fee">{shippingFee ? won(shippingFee) : '무료'}</dd>
            </div>
            {couponDiscount > 0 && (
              <div className="summary__row summary__discount">
                <dt>쿠폰 할인</dt>
                <dd data-testid="checkout-coupon-discount">-{won(couponDiscount)}</dd>
              </div>
            )}
            <div className="summary__row summary__total">
              <dt>최종 결제 금액</dt>
              <dd data-testid="checkout-total-amount">{won(totalAmount)}</dd>
            </div>
          </dl>

          {orderNo && (
            <p className="summary__hint" data-testid="checkout-order-no">
              주문번호 {orderNo}
            </p>
          )}

          {unavailable.length > 0 && (
            <div className="notice-box notice-box--error" role="alert" data-testid="checkout-error-message" style={{ marginTop: 16 }}>
              주문할 수 없는 상품이 포함되어 있습니다. 장바구니에서 확인해 주세요.
            </div>
          )}

          {failure && (
            <div className="notice-box notice-box--error" role="alert" data-testid="checkout-payment-failed" style={{ marginTop: 16 }}>
              <p style={{ margin: '0 0 4px' }}>결제에 실패했습니다.</p>
              <p style={{ margin: 0, fontWeight: 500 }} data-testid="checkout-error-message">
                {FAIL_TEXT[failure.code] ?? failure.message} <span className="muted">({failure.code})</span>
              </p>
              <button type="button" className="btn btn--secondary btn--sm btn--block" style={{ marginTop: 12 }} onClick={retry} data-testid="checkout-retry-btn">
                다시 결제
              </button>
            </div>
          )}

          <button
            type="submit"
            className="btn btn--accent btn--block"
            style={{ marginTop: 16 }}
            disabled={payMutation.isPending || unavailable.length > 0 || !!failure}
            aria-busy={payMutation.isPending}
            data-testid="checkout-pay-btn"
          >
            {payMutation.isPending ? (
              <>
                <Spinner label="결제 처리 중" /> 결제 처리 중…
              </>
            ) : (
              `${won(totalAmount)} 결제하기`
            )}
          </button>
          <p className="muted" style={{ fontSize: 12, marginTop: 10 }}>
            가상 결제입니다. 실제로 청구되지 않습니다.
          </p>
        </aside>
      </form>
    </div>
  );
}
