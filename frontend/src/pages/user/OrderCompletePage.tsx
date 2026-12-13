// U-005 결과 화면 — 주문 완료
import { Link, useParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { orderApi } from '../../api';
import { qk } from '../../hooks/queries';
import { ErrorState, PageLoading } from '../../components/ui';
import { errorMessage } from '../../api/client';
import { formatDateTime, won } from '../../utils/format';

export default function OrderCompletePage() {
  const { orderNo = '' } = useParams();
  const { data, isLoading, isError, error, refetch } = useQuery({ queryKey: qk.order(orderNo), queryFn: () => orderApi.detail(orderNo) });

  if (isLoading) return <PageLoading />;
  if (isError || !data)
    return (
      <div className="container" style={{ paddingTop: 40 }}>
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      </div>
    );

  const { order, payment } = data;
  return (
    <div className="container">
      <div className="result-card" data-testid="order-complete">
        <div className="result-card__icon" aria-hidden="true">
          ✓
        </div>
        <h1>주문이 완료되었습니다</h1>
        <p className="muted">가상 결제가 정상 처리되었습니다. 실제 배송은 이루어지지 않습니다.</p>
        <dl>
          <div className="summary__row">
            <dt>주문번호</dt>
            <dd data-testid="order-complete-order-no">{order.orderNo}</dd>
          </div>
          <div className="summary__row">
            <dt>결제 금액</dt>
            <dd data-testid="order-complete-amount">{won(payment?.amount ?? order.totalAmount)}</dd>
          </div>
          {order.couponDiscount > 0 && (
            <div className="summary__row summary__discount">
              <dt>쿠폰 할인</dt>
              <dd data-testid="order-complete-coupon-discount">-{won(order.couponDiscount)}</dd>
            </div>
          )}
          {order.pointUsed > 0 && (
            <div className="summary__row summary__discount">
              <dt>적립금 사용</dt>
              <dd data-testid="order-complete-point-used">-{won(order.pointUsed)}</dd>
            </div>
          )}
          {order.expectedPointEarn > 0 && (
            <div className="summary__row">
              <dt>적립 예정</dt>
              <dd data-testid="order-complete-expected-earn">{won(order.expectedPointEarn)} (구매 확정 시)</dd>
            </div>
          )}
          <div className="summary__row">
            <dt>결제 일시</dt>
            <dd>{payment ? formatDateTime(payment.paidAt) : '-'}</dd>
          </div>
          <div className="summary__row">
            <dt>받는 분</dt>
            <dd>{order.receiverName}</dd>
          </div>
        </dl>
        <div className="result-card__actions">
          <Link to={`/mypage/orders/${order.orderNo}`} className="btn btn--primary" data-testid="order-complete-detail-link">
            주문 상세 보기
          </Link>
          <Link to="/" className="btn btn--secondary">
            쇼핑 계속하기
          </Link>
        </div>
      </div>
    </div>
  );
}
