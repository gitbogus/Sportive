import type { AuditTargetType, ClaimReason, ClaimStatus, ClaimType, CouponUnusableReason, DiscountType, MemberCouponStatus, OrderStatus } from '../types';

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
  CLAIM_REQUESTED: '교환·반품 접수',
  RETURNING: '회수 중',
  CONFIRMED: '구매 확정',
  CANCELLED: '주문 취소',
  REFUNDED: '환불 완료',
};

export const CLAIM_TYPE_LABEL: Record<ClaimType, string> = { EXCHANGE: '교환', RETURN: '반품' };
export const CLAIM_REASON_LABEL: Record<ClaimReason, string> = {
  CHANGE_OF_MIND: '단순 변심',
  SIZE: '사이즈가 맞지 않음',
  DEFECT: '상품 불량',
  WRONG_ITEM: '오배송',
};
export const CLAIM_STATUS_LABEL: Record<ClaimStatus, string> = {
  REQUESTED: '접수',
  APPROVED: '승인 (회수 중)',
  REJECTED: '거절',
  COMPLETED: '완료',
};
/** 판매자 책임 사유(불량 · 오배송)는 반품 배송비가 없다 (BR-030) */
export const isSellerFault = (r: ClaimReason) => r === 'DEFECT' || r === 'WRONG_ITEM';

export const AUDIT_TARGET_LABEL: Record<AuditTargetType, string> = {
  PRODUCT: '상품',
  STOCK: '재고',
  ORDER: '주문',
  CLAIM: '교환·반품',
  MEMBER: '회원',
  COUPON: '쿠폰',
  POINT: '적립금',
};
export const AUDIT_ACTION_LABEL: Record<string, string> = {
  PRODUCT_CREATE: '상품 등록',
  PRODUCT_STATUS: '판매 상태 변경',
  STOCK_ADJUST: '재고 변경',
  ORDER_STATUS: '주문 상태 변경',
  MEMBER_STATUS: '회원 상태 변경',
  COUPON_CREATE: '쿠폰 생성',
  COUPON_UPDATE: '쿠폰 변경',
  COUPON_ISSUE: '쿠폰 지급',
  POINT_GRANT: '적립금 지급',
  POINT_REVOKE: '적립금 회수',
  CLAIM_APPROVE: '교환·반품 승인',
  CLAIM_REJECT: '교환·반품 거절',
  CLAIM_COMPLETE: '교환·반품 회수 완료',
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
