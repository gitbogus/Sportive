# SPORTIVE Frontend

React 18 + TypeScript + Vite · React Router · TanStack Query · Axios (기획서 1-9)

## 실행

백엔드(`../backend`, 포트 8080)를 먼저 실행한다. 개발 서버는 `/api` 요청을 8080으로 프록시한다.

```powershell
cd frontend
npm install
npm run dev        # http://localhost:5173
npm run build      # 타입 검사 + 프로덕션 빌드
```

- 테스트 계정·카드번호: [`../backend/README.md`](../backend/README.md)

## 구조

```
src/
├── api/            # index.ts(화면이 쓰는 API 함수와 응답 타입), client.ts(Axios·토큰·오류 변환)
├── components/     # 공통 UI (ProductCard, BarChart, ReviewModal, ui.tsx: 로딩·빈 화면·오류·모달 등)
├── hooks/          # useAuth, useToast, queries(카테고리 조회 포함)
├── layouts/        # UserLayout, AdminLayout, 권한 가드
├── pages/user/     # U-001 ~ U-008
├── pages/admin/    # A-001 ~ A-007
├── styles/         # 디자인 가이드(3-2) 토큰과 전체 스타일
├── types/          # API 응답 타입
└── utils/          # 포맷, 업무 규칙, 주문 상태 전이
```

상품 이미지는 외부 사진 대신 `components/ProductArt.tsx`가 품목별 SVG 일러스트로 그린다. 제품 색은 첫 번째 옵션 색, 디자인 변형·포인트 색·배경색·배경 무늬는 서버가 주는 `artIndex`(카테고리 안 등록 순번)로 정하므로 상품끼리 그림이 겹치지 않는다.

입력값은 화면에서 먼저 검사하지만 최종 판단은 백엔드가 한다. 서버 오류는 `{ code, message, status, errors }` 형식으로 받아 `ApiError`로 바꾼다.

## 자동화 테스트용 셀렉터

주요 요소에 `data-testid="화면-요소-종류"`를 붙였다 (기획서 3-5). 예: `product-detail-add-to-cart-btn`, `header-cart-count`, `checkout-pay-btn`, `checkout-error-message`.
