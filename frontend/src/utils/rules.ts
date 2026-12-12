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
  /** 받는 분: 완성된 한글 2~20자 (공백·영문·숫자·자음/모음만 있는 글자 불가) */
  koreanName: (v: string) => (/^[가-힣]{2,20}$/.test(v) ? '' : '받는 분은 한글 2~20자로 입력해 주세요.'),
  required: (label: string) => (v: string) => (v.trim() ? '' : `${label}을(를) 입력해 주세요.`),
};

/** 입력 중 한글 이외 글자를 지운다. 입력기 조합 중인 자음·모음(ㄱ, ㅏ 등)은 남겨 둬야 한글 입력이 끊기지 않는다 */
export const onlyHangul = (v: string) => v.replace(/[^ㄱ-ㅎㅏ-ㅣ가-힣\u1100-\u11FF]/g, '').slice(0, 20);

/** 숫자만 남기고 000-0000-0000 형태로 하이픈을 넣는다 (최대 11자리) */
export const formatPhone = (v: string) => {
  const d = v.replace(/\D/g, '').slice(0, 11);
  if (d.length <= 3) return d;
  if (d.length <= 7) return `${d.slice(0, 3)}-${d.slice(3)}`;
  return `${d.slice(0, 3)}-${d.slice(3, 7)}-${d.slice(7)}`;
};
