import type { OrderStatus } from '../types';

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
