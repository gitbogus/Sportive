import type { OrderStatus } from '../types';

/** 2-5 주문 상태 전이표 중 관리자가 바꿀 수 있는 전이 */
export const ADMIN_TRANSITIONS: Partial<Record<OrderStatus, OrderStatus[]>> = {
  PAID: ['PREPARING', 'REFUNDED'],
  PREPARING: ['SHIPPING', 'REFUNDED'],
  SHIPPING: ['DELIVERED'],
};

/** BR-002: 회원 취소 가능 상태 (ORDERED·PAYMENT_FAILED는 주문 취소, PAID·PREPARING은 환불) */
export const MEMBER_CANCELABLE: OrderStatus[] = ['ORDERED', 'PAYMENT_FAILED', 'PAID', 'PREPARING'];

/** 결제가 성공한 적이 있는(매출 집계 대상) 상태 */
export const PAID_STATUSES: OrderStatus[] = ['PAID', 'PREPARING', 'SHIPPING', 'DELIVERED', 'CLAIM_REQUESTED', 'RETURNING', 'CONFIRMED', 'REFUNDED'];

/** 진행 중 주문 — 회원 탈퇴 불가 조건 (MEM-007) */
export const ACTIVE_STATUSES: OrderStatus[] = ['ORDERED', 'PAID', 'PREPARING', 'SHIPPING', 'CLAIM_REQUESTED', 'RETURNING'];
