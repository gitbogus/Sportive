// 업무 규칙(2-13)과 입력 검증 규칙(2-2) — 백엔드가 최종 기준이며 프론트는 같은 규칙으로 사전 검사한다.

/** BR-005: 50,000원 이상 무료, 미만 3,000원 (상품이 없으면 0) */
export const FREE_SHIPPING_THRESHOLD = 50_000;
export const SHIPPING_FEE = 3_000;
export const calcShippingFee = (itemsAmount: number) =>
  itemsAmount <= 0 || itemsAmount >= FREE_SHIPPING_THRESHOLD ? 0 : SHIPPING_FEE;

export const MAX_CART_QTY = 99;
export const MAX_CART_LINES = 50;
export const LOW_STOCK_THRESHOLD = 10;

export const validators = {
  loginId: (v: string) => (/^[a-z0-9]{4,20}$/.test(v) ? '' : '아이디는 영문 소문자·숫자 4~20자입니다.'),
  password: (v: string) =>
    v.length >= 8 && v.length <= 20 && /[A-Za-z]/.test(v) && /\d/.test(v) && /[^A-Za-z0-9]/.test(v)
      ? ''
      : '비밀번호는 8~20자, 영문·숫자·특수문자를 각 1개 이상 포함해야 합니다.',
  name: (v: string) => (v.trim().length >= 2 && v.trim().length <= 20 ? '' : '이름은 2~20자입니다.'),
  email: (v: string) => (/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(v) ? '' : '이메일 형식이 올바르지 않습니다.'),
  phone: (v: string) => (/^010-\d{4}-\d{4}$/.test(v) ? '' : '연락처는 010-0000-0000 형식입니다.'),
  required: (label: string) => (v: string) => (v.trim() ? '' : `${label}을(를) 입력해 주세요.`),
};
