import type { CouponUnusableReason, DiscountType, MemberCouponStatus, OrderStatus } from '../types';

export const won = (n: number) => `${n.toLocaleString('ko-KR')}원`;

// BR-010: 화면 표시는 Asia/Seoul 기준
export const formatDate = (iso: string) =>
  new Date(iso).toLocaleDateString('ko-KR', { timeZone: 'Asia/Seoul', year: 'numeric', month: '2-digit', day: '2-digit' });

export const formatDateTime = (iso: string) =>
  new Date(iso).toLocaleString('ko-KR', {
    timeZone: 'Asia/Seoul',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  });

/** YYYY-MM-DD (Asia/Seoul) */
export const seoulDateKey = (d: Date | string) =>
  new Date(d).toLocaleDateString('sv-SE', { timeZone: 'Asia/Seoul' });

export const ORDER_STATUS_LABEL: Record<OrderStatus, string> = {
  ORDERED: '주문 접수',
  PAID: '결제 완료',
  PAYMENT_FAILED: '결제 실패',
  PREPARING: '배송 준비',
  SHIPPING: '배송 중',
  DELIVERED: '배송 완료',
  CONFIRMED: '구매 확정',
  CANCELLED: '주문 취소',
  REFUNDED: '환불 완료',
};

export const maskPhone = (p: string) => p.replace(/^(\d{3})-(\d{2})\d{2}-(\d{2})\d{2}$/, '$1-$2**-$3**');
export const maskEmail = (e: string) => e.replace(/^(.{2})[^@]*(@.*)$/, '$1***$2');

// ── 쿠폰 ──
/** 혜택 표기: 10% 할인 (최대 5,000원) / 5,000원 할인 */
export const couponBenefit = (c: { discountType: DiscountType; discountValue: number; maxDiscount?: number }) =>
  c.discountType === 'PERCENT' ? `${c.discountValue}% 할인${c.maxDiscount ? ` (최대 ${won(c.maxDiscount)})` : ''}` : `${won(c.discountValue)} 할인`;

export const couponCondition = (minOrderAmount: number) => (minOrderAmount > 0 ? `${won(minOrderAmount)} 이상 구매 시` : '금액 제한 없음');

export const COUPON_REASON_LABEL: Record<CouponUnusableReason, string> = {
  USED: '이미 사용함',
  EXPIRED: '기간 만료',
  NOT_STARTED: '사용 기간 전',
  STOPPED: '사용 중지',
  MIN_ORDER_AMOUNT: '최소 주문 금액 미달',
};

export const MEMBER_COUPON_STATUS_LABEL: Record<MemberCouponStatus, string> = {
  AVAILABLE: '사용 가능',
  USED: '사용 완료',
  EXPIRED: '기간 만료',
};
