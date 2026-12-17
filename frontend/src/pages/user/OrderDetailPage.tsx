// U-006 마이페이지 — 주문 상세 / 배송 조회 / 취소 / 구매 확정 / 리뷰 작성 / 교환·반품 신청 (CLM-001)
import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { orderApi, reviewApi } from '../../api';
import { qk } from '../../hooks/queries';
import { useToast } from '../../hooks/useToast';
import { ErrorState, ForbiddenView, NotFoundView, PageLoading, StatusBadge } from '../../components/ui';
import { ReviewModal } from '../../components/ReviewModal';
import { ClaimSection } from '../../components/ClaimSection';
import { errorMessage, isApiError } from '../../api/client';
import { formatDateTime, ORDER_STATUS_LABEL, won } from '../../utils/format';
import { MEMBER_CANCELABLE } from '../../utils/orderRules';
import type { OrderItem } from '../../types';

export default function OrderDetailPage() {
  const { orderNo = '' } = useParams();
  const qc = useQueryClient();
  const toast = useToast();
  const [reviewTarget, setReviewTarget] = useState<OrderItem>();
  const { data, isLoading, isError, error, refetch } = useQuery({ queryKey: qk.order(orderNo), queryFn: () => orderApi.detail(orderNo) });

  const refresh = () => {
    qc.invalidateQueries({ queryKey: qk.order(orderNo) });
    qc.invalidateQueries({ queryKey: qk.orders });
    qc.invalidateQueries({ queryKey: ['points'] }); // 구매 확정 적립 · 취소 복구
  };
  const cancel = useMutation({
    mutationFn: () => orderApi.cancel(orderNo),
    onSuccess: (o) => {
      refresh();
      qc.invalidateQueries({ queryKey: ['product'] });
      toast(o.status === 'REFUNDED' ? '주문이 취소되고 환불 처리되었습니다.' : '주문이 취소되었습니다.');
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });
  const confirm = useMutation({
    mutationFn: () => orderApi.confirm(orderNo),
    onSuccess: (o) => {
      refresh();
      toast(o.pointEarned > 0 ? `구매가 확정되어 적립금 ${won(o.pointEarned)}이 적립되었습니다.` : '구매가 확정되었습니다. 리뷰를 작성할 수 있어요.');
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  });
  const writeReview = useMutation({
    mutationFn: ({ rating, content }: { rating: number; content: string }) => reviewApi.create(reviewTarget!.orderItemId, rating, content),
    onSuccess: (r) => {
      refresh();
      qc.invalidateQueries({ queryKey: ['reviews', r.productId] });
      qc.invalidateQueries({ queryKey: qk.product(r.productId) });
      qc.invalidateQueries({ queryKey: ['my-reviews'] });
      setReviewTarget(undefined);
      toast('리뷰가 등록되었습니다. 적립금 500원이 적립되었어요.');
    },
  });

  if (isError && isApiError(error) && error.status === 403) return <ForbiddenView />;
  if (isError && isApiError(error) && error.status === 404) return <NotFoundView />;
  if (isLoading) return <PageLoading />;
  if (isError || !data)
    return (
      <div className="container" style={{ paddingTop: 40 }}>
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      </div>
    );

  const { order, payment } = data;
  const canCancel = MEMBER_CANCELABLE.includes(order.status);

  return (
    <div className="container" data-testid="order-detail">
      <div className="page-head">
        <nav className="breadcrumb">
          <Link to="/mypage">마이페이지</Link>
          <span aria-hidden="true">›</span>
          <span>주문 상세</span>
        </nav>
        <h1 style={{ display: 'flex', alignItems: 'center', gap: 12, flexWrap: 'wrap' }}>
          <span data-testid="order-detail-order-no">{order.orderNo}</span>
          <StatusBadge status={order.status} />
        </h1>
      </div>

      <h2 className="panel-title" style={{ fontSize: 18 }}>
        주문 상품
      </h2>
      <table className="info-table">
        <thead>
          <tr>
            <th style={{ width: 'auto' }}>상품</th>
            <th style={{ width: 120 }}>수량</th>
            <th style={{ width: 140 }}>금액 (주문 당시)</th>
            <th style={{ width: 140 }}>리뷰</th>
          </tr>
        </thead>
        <tbody>
          {order.items.map((it) => (
            <tr key={it.orderItemId} data-testid="order-detail-item">
              <td>
                <Link to={`/products/${it.productId}`} style={{ fontWeight: 700 }}>
                  {it.productName}
                </Link>
                <div className="muted" style={{ fontSize: 13 }}>
                  {it.optionName} · {won(it.unitPrice)}
                </div>
              </td>
              <td>{it.quantity}개</td>
              <td>{won(it.lineAmount)}</td>
              <td>
                {order.status === 'CONFIRMED' &&
                  (it.reviewed ? (
                    <span className="badge badge--gray">작성 완료</span>
                  ) : (
                    <button type="button" className="btn btn--accent btn--xs" onClick={() => setReviewTarget(it)} data-testid="order-detail-write-review-btn">
                      리뷰 작성
                    </button>
                  ))}
              </td>
            </tr>
          ))}
        </tbody>
      </table>

      <div className="two-col">
        <div>
          <h2 className="panel-title" style={{ fontSize: 18 }}>
            배송 정보
          </h2>
          <table className="info-table">
            <tbody>
              <tr>
                <th>받는 분</th>
                <td>
                  {order.receiverName} · {order.receiverPhone}
                </td>
              </tr>
              <tr>
                <th>주소</th>
                <td>{order.shippingAddress}</td>
              </tr>
              <tr>
                <th>배송 상태</th>
                <td data-testid="order-detail-delivery-status">{ORDER_STATUS_LABEL[order.status]}</td>
              </tr>
              <tr>
                <th>운송장 번호</th>
                <td data-testid="order-detail-tracking-no">{order.trackingNo ?? '발급 전'}</td>
              </tr>
            </tbody>
          </table>

          <h2 className="panel-title" style={{ fontSize: 18 }}>
            상태 이력
          </h2>
          <ol className="timeline" data-testid="order-detail-history">
            {order.history.map((h, i) => (
              <li key={i}>
                <time>{formatDateTime(h.changedAt)}</time>
                <span>
                  {h.fromStatus ? `${ORDER_STATUS_LABEL[h.fromStatus]} → ` : ''}
                  <strong>{ORDER_STATUS_LABEL[h.toStatus]}</strong>
                </span>
              </li>
            ))}
          </ol>
        </div>

        <aside className="summary">
          <h2>결제 정보</h2>
          <dl>
            <div className="summary__row">
              <dt>상품 금액</dt>
              <dd>{won(order.itemsAmount)}</dd>
            </div>
            <div className="summary__row">
              <dt>배송비</dt>
              <dd>{order.shippingFee ? won(order.shippingFee) : '무료'}</dd>
            </div>
            {order.couponDiscount > 0 && (
              <div className="summary__row summary__discount">
                <dt>쿠폰 할인{order.couponName ? ` (${order.couponName})` : ''}</dt>
                <dd data-testid="order-detail-coupon-discount">-{won(order.couponDiscount)}</dd>
              </div>
            )}
            {order.pointUsed > 0 && (
              <div className="summary__row summary__discount">
                <dt>적립금 사용</dt>
                <dd data-testid="order-detail-point-used">-{won(order.pointUsed)}</dd>
              </div>
            )}
            <div className="summary__row summary__total">
              <dt>결제 금액</dt>
              <dd data-testid="order-detail-total">{won(order.totalAmount)}</dd>
            </div>
            {payment && (
              <div className="summary__row">
                <dt>결제 수단</dt>
                <dd>
                  테스트 카드 ({payment.cardLast4}) · {payment.status === 'SUCCESS' ? '승인' : payment.status === 'CANCELLED' ? '취소' : '실패'}
                </dd>
              </div>
            )}
            {order.status === 'CONFIRMED' && order.pointEarned > 0 ? (
              <div className="summary__row">
                <dt>구매 적립</dt>
                <dd data-testid="order-detail-point-earned">{won(order.pointEarned)} 적립 완료</dd>
              </div>
            ) : (
              ['PAID', 'PREPARING', 'SHIPPING', 'DELIVERED'].includes(order.status) &&
              order.expectedPointEarn > 0 && (
                <div className="summary__row">
                  <dt>적립 예정</dt>
                  <dd data-testid="order-detail-expected-earn">{won(order.expectedPointEarn)} (구매 확정 시)</dd>
                </div>
              )
            )}
          </dl>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 8, marginTop: 20 }}>
            {order.status === 'DELIVERED' && (
              <button type="button" className="btn btn--primary btn--block" disabled={confirm.isPending} onClick={() => confirm.mutate()} data-testid="order-detail-confirm-btn">
                구매 확정
              </button>
            )}
            {canCancel && (
              <button
                type="button"
                className="btn btn--danger btn--block"
                disabled={cancel.isPending}
                onClick={() => window.confirm('주문을 취소할까요? 전체 취소만 가능합니다.') && cancel.mutate()}
                data-testid="order-detail-cancel-btn"
              >
                주문 취소
              </button>
            )}
            <Link to="/mypage" className="btn btn--secondary btn--block">
              주문 목록
            </Link>
          </div>
        </aside>
      </div>

      <ClaimSection order={order} />

      {reviewTarget && (
        <ReviewModal
          title={`리뷰 작성 · ${reviewTarget.productName}`}
          pending={writeReview.isPending}
          serverError={writeReview.error ? errorMessage(writeReview.error) : undefined}
          onSubmit={(rating, content) => writeReview.mutate({ rating, content })}
          onClose={() => {
            setReviewTarget(undefined);
            writeReview.reset();
          }}
        />
      )}
    </div>
  );
}
