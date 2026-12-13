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

// ── 적립금 ──
export const POINT_TYPE_LABEL: Record<string, string> = {
  EARN: '적립',
  USE: '사용',
  RESTORE: '복구',
  EXPIRE: '소멸',
  REVOKE: '회수',
};
export const POINT_REASON_LABEL: Record<string, string> = {
  SIGNUP: '가입 축하 적립',
  PURCHASE: '구매 확정 적립',
  REVIEW: '리뷰 작성 적립',
  ADMIN: '관리자',
  ORDER_USE: '주문 사용',
  ORDER_REFUND: '주문 취소 복구',
  EXPIRED: '유효기간 만료',
};
/** 적립금 금액: +1,000원 / -500원 */
export const signedWon = (n: number) => `${n > 0 ? '+' : n < 0 ? '-' : ''}${Math.abs(n).toLocaleString('ko-KR')}원`;
