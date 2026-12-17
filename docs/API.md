# SPORTIVE API 명세서

Spring Boot 백엔드(`backend/`)의 REST API. 코드 기준으로 작성했고, 요청·응답 예시는 로컬 서버에서 실제로 받은 값이다.
흐름 전체를 자동으로 확인하려면 [`postman/Sportive.postman_collection.json`](../postman/Sportive.postman_collection.json) 을 쓴다 ([backend/README.md](../backend/README.md#api-테스트-postman)).

## 목차

1. [공통 규칙](#1-공통-규칙)
2. [인증·회원](#2-인증회원)
3. [상품](#3-상품)
4. [장바구니](#4-장바구니)
5. [주문·결제](#5-주문결제)
6. [리뷰](#6-리뷰)
7. [공지·문의](#7-공지문의)
8. [관리자](#8-관리자)
9. [오류 코드](#9-오류-코드)
10. [상태값(enum)](#10-상태값enum)

---

## 1. 공통 규칙

| 항목 | 값 |
|---|---|
| 기본 주소 | `http://localhost:8080/api/v1` (프론트엔드 개발 서버는 `/api` 를 이 주소로 넘긴다) |
| 형식 | 요청·응답 모두 `application/json; charset=UTF-8` |
| 시간 | `Instant` 는 UTC ISO-8601 (`2026-12-09T03:12:45.123Z`), 날짜(`LocalDate`)는 `YYYY-MM-DD`. 일 단위 집계는 서울 시간 기준 |
| 금액 | 원 단위 정수 |

### 인증

- `POST /auth/login` 으로 받은 `accessToken` 을 `Authorization: Bearer <token>` 헤더로 보낸다.
- **Access 토큰** 30분 (`sportive.jwt.access-token-minutes`, 환경 변수 `JWT_ACCESS_MINUTES`). 로그인 응답 `expiresIn`(초).
- **Refresh 토큰** 14일. 응답 본문이 아니라 `sportive_rt` 쿠키로 내려간다 (`HttpOnly` · `SameSite=Lax` · `Path=/api/v1/auth`, HTTPS 면 `Secure`). DB 에는 SHA-256 해시만 저장한다 (BR-026).
- Access 토큰이 만료되면 401 `TOKEN_EXPIRED` → `POST /auth/refresh` 로 새 Access 토큰을 받고 원래 요청을 다시 보낸다. 화면(axios)은 이 과정을 자동으로 하며, 갱신은 탭 · 창이 여러 개여도 한 번에 하나씩 한다.
- **회전 · 재사용 탐지**: 갱신할 때마다 Refresh 토큰도 새로 바뀌고 이전 토큰은 폐기된다. 이미 쓴(폐기된) 토큰이 다시 오면 탈취로 보고 그 회원의 Refresh 토큰을 **모두** 폐기한다.
- 비밀번호 변경 · 탈퇴 · 관리자 정지 시 그 회원의 Refresh 토큰을 모두 폐기한다 (발급된 Access 토큰은 정지 · 탈퇴면 즉시, 비밀번호 변경이면 30분 안에 만료).
- 표의 **권한** 열: `공개` 토큰 없이 호출 가능 · `회원` 로그인 필요 · `관리자` ADMIN 권한 필요(`/admin/**` 전체).
- 토큰이 없거나 잘못되면 401 `UNAUTHORIZED`, 만료됐으면 401 `TOKEN_EXPIRED`, 권한이 부족하면 403 `FORBIDDEN`.

### 오류 응답

모든 오류는 같은 형식이다. `errors` 는 필드별 입력 오류가 있을 때만 온다.

```json
{
  "code": "VALIDATION_ERROR",
  "message": "입력값을 확인해 주세요.",
  "status": 400,
  "traceId": "3f9a1c2e",
  "errors": [
    { "field": "receiverPhone", "reason": "연락처는 010-0000-0000 형식입니다." }
  ]
}
```

`traceId` 는 서버 로그에서 같은 요청을 찾을 때 쓴다. 코드 목록은 [9. 오류 코드](#9-오류-코드).

### 페이지 응답

목록 중 페이지가 있는 API는 아래 형식이다. `page` 는 0부터 시작하고, 범위를 넘으면 마지막 페이지로 보정된다.

```json
{
  "content": [ ... ],
  "page": { "number": 0, "size": 20, "totalElements": 132, "totalPages": 7 }
}
```

### 입력 규칙

| 필드 | 규칙 |
|---|---|
| 아이디 | 영문 소문자·숫자 4~20자 |
| 비밀번호 | 8~20자, 영문·숫자·특수문자 각 1개 이상 |
| 이름 | 2~20자 |
| 이메일 | `a@b.c` 형식, 100자 이하 |
| 연락처 | `010-0000-0000` |
| 우편번호 | 숫자 5자리 |

### 업무 규칙

| 규칙 | 값 |
|---|---|
| 배송비 | 상품 금액 50,000원 이상 무료, 미만 3,000원 |
| 장바구니 | 한 옵션 최대 99개, 최대 50개 품목 |
| 재고 부족 기준 | 10개 이하 |
| 로그인 잠금 | 5회 연속 실패 시 10분 잠금, 성공하면 실패 횟수 초기화 |
| 재고 차감 | 주문 시점이 아니라 **결제 성공 시점**에 차감, 환불하면 복원 |

---

## 2. 인증·회원

| 메서드 | 경로 | 권한 | 설명 | 성공 |
|---|---|---|---|---|
| POST | `/auth/login` | 공개 | 로그인 | 200 |
| POST | `/auth/refresh` | 공개 (Refresh 쿠키) | Access 토큰 재발급 + Refresh 토큰 회전 | 200 |
| POST | `/auth/logout` | 공개 (Refresh 쿠키) | 이 기기 로그아웃: Refresh 토큰 폐기, 쿠키 삭제 | 204 |
| POST | `/auth/logout-all` | 회원 | 모든 기기에서 로그아웃: 그 회원의 Refresh 토큰 전부 폐기 | 204 |
| GET | `/auth/check-id?loginId=` | 공개 | 아이디 사용 가능 여부 | 200 |
| POST | `/auth/signup` | 공개 | 회원가입 | 201 |
| GET | `/members/me` | 회원 | 내 정보 | 200 |
| PATCH | `/members/me` | 회원 | 내 정보·배송지 수정 | 200 |
| GET | `/members/me/address` | 회원 | 기본 배송지 (없으면 빈 응답) | 200 |
| PATCH | `/members/me/password` | 회원 | 비밀번호 변경 | 204 |
| DELETE | `/members/me` | 회원 | 회원 탈퇴 | 204 |

### POST /auth/login

```json
// 요청
{ "loginId": "user1", "password": "Test1234!" }

// 200  (+ Set-Cookie: sportive_rt=...; Max-Age=1209600; Path=/api/v1/auth; HttpOnly; SameSite=Lax)
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "expiresIn": 1800,
  "member": {
    "memberId": 2, "loginId": "user1", "name": "김스포", "email": "user1@sportive.test",
    "phone": "010-1234-0001", "role": "USER", "status": "ACTIVE", "createdAt": "2026-11-01T00:00:00Z"
  }
}
```

| 오류 | 언제 |
|---|---|
| 401 `INVALID_CREDENTIALS` | 아이디가 없거나 비밀번호가 틀림 (어느 쪽인지 알려주지 않는다), 탈퇴 회원 |
| 423 `LOGIN_LOCKED` | 5회 연속 실패 후 10분 이내 |
| 403 `MEMBER_SUSPENDED` | 정지 회원 (비밀번호가 맞을 때만 알려준다) |

### POST /auth/refresh

본문 없이 호출한다. `sportive_rt` 쿠키를 읽어 회전하고 로그인과 같은 형식(`accessToken`, `expiresIn`, `member`)과 새 쿠키를 돌려준다.

| 오류 | 언제 |
|---|---|
| 401 `REFRESH_TOKEN_INVALID` | 쿠키 없음, 모르는 토큰, 만료(14일), 로그아웃으로 폐기, **이미 쓴 토큰 재사용**(→ 그 회원 토큰 전부 폐기), 정지 · 탈퇴 회원. 응답에서 쿠키도 지운다 |

### GET /auth/check-id

`?loginId=newuser1` → `{ "available": true }`

### POST /auth/signup

```json
// 요청
{ "loginId": "newuser1", "password": "Abcd1234!", "name": "홍길동", "email": "new@example.com", "phone": "010-1111-2222" }
```

201 응답은 `member` 객체(위 로그인 응답의 `member` 와 같은 형식). 가입 후 바로 로그인되지 않으니 `/auth/login` 을 따로 호출한다.

| 오류 | 언제 |
|---|---|
| 400 `VALIDATION_ERROR` | 입력 규칙 위반 (`errors` 에 필드별 사유) |
| 409 `DUPLICATE_LOGIN_ID` | 이미 있는 아이디 |
| 409 `DUPLICATE_EMAIL` | 이미 가입된 이메일 (대소문자 무시) |

### PATCH /members/me

```json
{
  "name": "김스포", "phone": "010-1234-0001",
  "address": { "recipient": "김스포", "phone": "010-1234-0001", "zipcode": "06236", "address1": "서울특별시 강남구 테헤란로 123", "address2": "스포티브빌딩 5층" }
}
```

`address` 를 빼면 배송지는 그대로 둔다. 응답은 수정된 `member`.

### GET /members/me/address

```json
{ "recipient": "김스포", "phone": "010-1234-0001", "zipcode": "06236", "address1": "서울특별시 강남구 테헤란로 123", "address2": "스포티브빌딩 5층" }
```

### PATCH /members/me/password

`{ "current": "Test1234!", "next": "NewPass12!" }` → 204

| 오류 | 언제 |
|---|---|
| 400 `INVALID_PASSWORD` | 현재 비밀번호가 틀림 |
| 400 `VALIDATION_ERROR` | 새 비밀번호가 규칙 위반 |

### DELETE /members/me

장바구니를 비우고 상태를 `WITHDRAWN` 으로 바꾼다. 진행 중 주문(`ORDERED`·`PAID`·`PREPARING`·`SHIPPING`)이 있으면 409 `HAS_ACTIVE_ORDERS`.

---

## 3. 상품

| 메서드 | 경로 | 권한 | 설명 | 성공 |
|---|---|---|---|---|
| GET | `/categories` | 공개 | 카테고리 트리 | 200 |
| GET | `/brands` | 공개 | 브랜드 목록 | 200 |
| GET | `/products` | 공개 | 상품 목록·검색 (페이지) | 200 |
| GET | `/products/{productId}` | 공개 | 상품 상세 + 옵션 | 200 |
| GET | `/products/{productId}/reviews?sort=` | 공개 | 상품 리뷰 목록 | 200 |

### GET /categories

대분류(depth 1) 6개와 그 아래 중분류(depth 2). 값이 없는 필드는 생략된다 (대분류의 `parentId`, 중분류의 `children`).

```json
[
  { "categoryId": 1, "name": "운동화", "depth": 1,
    "children": [ { "categoryId": 11, "parentId": 1, "name": "러닝화", "depth": 2 } ] }
]
```

### GET /brands

`["AEROFIT", "KINETIQ", "PEAKLINE", "SPORTIVE", "STRIDEX", "VOLTA"]`

### GET /products

판매중(`ON_SALE`) 상품만 나온다.

| 파라미터 | 설명 |
|---|---|
| `categoryId` | 대분류를 주면 하위 중분류까지 포함 |
| `q` | 상품명·브랜드 검색어, 2~50자 (1자면 400) |
| `minPrice`, `maxPrice` | 0 이상, `minPrice ≤ maxPrice` |
| `brand` | 쉼표로 여러 개: `VOLTA,AEROFIT` |
| `excludeSoldOut` | `true` 면 모든 옵션이 품절인 상품 제외 |
| `sort` | `latest`(기본) · `popular`(판매량) · `priceAsc` · `priceDesc` |
| `page`, `size` | 기본 0, 20 (size 최대 100) |

`content` 의 각 항목(`ProductSummary`):

```json
{
  "productId": 2, "productCode": "SPT-012-00002", "name": "스위프트 농구화 프로", "brand": "PEAKLINE", "price": 127000,
  "categoryId": 12, "status": "ON_SALE", "salesCount": 504, "avgRating": 5.0, "reviewCount": 1,
  "createdAt": "2026-01-17T21:39:09Z", "soldOut": false, "mainColor": "화이트", "artIndex": 0
}
```

`mainColor`·`artIndex` 는 프론트엔드가 상품 이미지(SVG)를 그릴 때 쓴다.

### GET /products/batch

최근 본 상품(RCV-001) 표시용. `ids=12,5,9` (최대 20개). 요청 순서대로, 중복은 한 번만, **판매 중인 상품만** 돌려준다 (없는 · 판매 종료 상품은 빠짐). 응답은 상품 목록과 같은 요약 배열.

### GET /products/{productId}

`ProductSummary` 필드에 `description`, `options` 가 붙는다. 판매 종료 상품도 조회된다. 없으면 404 `PRODUCT_NOT_FOUND`.

```json
{
  "productId": 2, "...": "ProductSummary 필드",
  "description": "PEAKLINE의 스위프트 농구화 프로은(는) ...",
  "options": [
    { "optionId": 7, "productId": 2, "size": "240", "color": "화이트", "extraPrice": 0, "stock": 0 },
    { "optionId": 8, "productId": 2, "size": "250", "color": "화이트", "extraPrice": 0, "stock": 33 }
  ]
}
```

### GET /products/{productId}/reviews

`sort` = `latest`(기본) · `rating`(평점 높은 순). 숨김 리뷰는 빠지고, 작성자 아이디는 앞 2자만 보인다.

```json
{
  "reviewCount": 1, "avgRating": 5.0,
  "distribution": [ { "score": 5, "count": 1 }, { "score": 4, "count": 0 }, { "score": 3, "count": 0 }, { "score": 2, "count": 0 }, { "score": 1, "count": 0 } ],
  "content": [
    { "reviewId": 71, "productId": 2, "memberLoginId": "me***", "rating": 5, "content": "생각보다 조금 작게 나온 것 같아요. 반 치수 크게 추천합니다.", "createdAt": "2026-11-26T19:48:31Z", "isHidden": false }
  ]
}
```

---

## 4. 장바구니

모두 **회원** 권한.

| 메서드 | 경로 | 설명 | 성공 |
|---|---|---|---|
| GET | `/cart-items` | 장바구니 목록 | 200 |
| POST | `/cart-items` | 담기 (같은 옵션이면 수량 합산) | 201 (본문 없음) |
| PATCH | `/cart-items/{cartItemId}` | 수량 변경 | 204 |
| DELETE | `/cart-items?ids=1,2` | 선택 삭제, `ids` 를 빼면 전체 비우기 | 204 |

### GET /cart-items

```json
[
  {
    "cartItemId": 15, "optionId": 8, "productId": 2, "categoryId": 12, "productName": "스위프트 농구화 프로", "brand": "PEAKLINE",
    "optionName": "화이트 / 250", "color": "화이트", "artIndex": 0, "unitPrice": 127000, "quantity": 2, "stock": 33,
    "available": true
  }
]
```

구매할 수 없는 줄은 `"available": false` 와 `unavailableReason` (`판매 종료` · `품절` · `재고 부족 (3개 남음)`)이 붙는다.

### POST /cart-items

`{ "optionId": 8, "quantity": 2 }`

| 오류 | 언제 |
|---|---|
| 400 `VALIDATION_ERROR` | `optionId` 없음, 수량 1 미만 |
| 404 `OPTION_NOT_FOUND` | 없는 옵션 |
| 409 `PRODUCT_NOT_ON_SALE` | 판매 종료 상품 |
| 409 `CART_QUANTITY_LIMIT` | 합산 수량이 99개 초과 |
| 409 `OUT_OF_STOCK` | 합산 수량이 재고보다 많음 |
| 409 `CART_LIMIT_EXCEEDED` | 이미 50개 품목 |

### PATCH /cart-items/{cartItemId}

`{ "quantity": 3 }` — 1~99, 재고 이하. 남의 장바구니 항목이면 404 `CART_ITEM_NOT_FOUND`.

---

## 5. 주문·결제

모두 **회원** 권한. 주문 흐름: `주문서 미리보기 → 주문 생성(ORDERED) → 결제(PAID) → 관리자 배송 처리 → 구매 확정`.

**자동 처리 (BR-027, 처리 주체 `SYSTEM` 으로 상태 이력에 남는다)**

| 배치 | 시각 (서울) | 대상 → 결과 |
|---|---|---|
| 미결제 자동 취소 (ORD-008) | 5분마다 | 접수 후 30분이 지난 `ORDERED` · `PAYMENT_FAILED` → `CANCELLED` (결제 전이라 재고 · 쿠폰 · 적립금은 그대로) |
| 자동 구매 확정 (ORD-007) | 매일 03:00 | 배송 완료 후 7일이 지난 `DELIVERED` → `CONFIRMED` + 구매 적립 1% (회원이 직접 확정할 때와 같음) |
| Refresh 토큰 정리 | 매일 03:30 | 만료된 지 하루 지난 토큰 삭제 |

환경 변수 `JOBS_ENABLED=false` 면 배치를 모두 끈다 (CI 회귀 테스트 환경).

| 메서드 | 경로 | 설명 | 성공 |
|---|---|---|---|
| POST | `/orders/preview` | 주문서 금액 계산 | 200 |
| POST | `/orders` | 주문 생성 | 201 |
| GET | `/orders?status=&months=` | 내 주문 목록 | 200 |
| GET | `/orders/{orderNo}` | 주문 상세 + 결제 정보 | 200 |
| POST | `/orders/{orderNo}/cancel` | 주문 취소 / 환불 | 200 |
| POST | `/orders/{orderNo}/confirm` | 구매 확정 | 200 |
| POST | `/payments` | 결제 (`Idempotency-Key` 헤더 필수) | 200 |

### POST /orders/preview

```json
// 요청 — lines: 1개 이상, 수량 1~99, 같은 옵션 중복 불가
{ "lines": [ { "optionId": 8, "quantity": 2 } ] }

// 200 — items 는 장바구니 줄과 같은 형식. 구매 가능한 줄만 금액에 들어간다
{ "items": [ { "optionId": 8, "quantity": 2, "unitPrice": 127000, "available": true, "...": "" } ],
  "itemsAmount": 254000, "shippingFee": 0, "totalAmount": 254000 }
```

### POST /orders

```json
{
  "lines": [ { "optionId": 8, "quantity": 2 } ],
  "fromCart": true,
  "receiverName": "김스포", "receiverPhone": "010-1234-0001",
  "zipcode": "06236", "address1": "서울특별시 강남구 테헤란로 123", "address2": "5층"
}
```

- `fromCart: true` 면 결제에 성공했을 때 해당 옵션을 장바구니에서 지운다. 바로구매는 `false`.
- 재고는 이 시점에 차감하지 않는다. 대신 주문 시점에 재고·판매 상태를 한 번 확인한다.

201 응답(`OrderDto`):

```json
{
  "orderId": 41, "orderNo": "ORD-20261209-000041", "memberId": 2, "memberLoginId": "user1", "status": "ORDERED",
  "items": [ { "orderItemId": 77, "productId": 2, "optionId": 8, "productName": "스위프트 농구화 프로", "optionName": "화이트 / 250",
               "unitPrice": 127000, "quantity": 2, "lineAmount": 254000, "reviewed": false } ],
  "itemsAmount": 254000, "shippingFee": 0, "totalAmount": 254000,
  "receiverName": "김스포", "receiverPhone": "010-1234-0001", "shippingAddress": "(06236) 서울특별시 강남구 테헤란로 123 5층",
  "orderedAt": "2026-12-09T03:12:45Z",
  "history": [ { "fromStatus": null, "toStatus": "ORDERED", "changedBy": "user1", "changedAt": "2026-12-09T03:12:45Z" } ],
  "isTest": false
}
```

`trackingNo` 는 배송 준비 이후에만 나온다. 주문번호 형식: `ORD-YYYYMMDD-NNNNNN`.

| 오류 | 언제 |
|---|---|
| 400 `VALIDATION_ERROR` | 배송지 입력 오류, `lines` 비었음·수량 범위·중복 옵션 |
| 404 `OPTION_NOT_FOUND` | 없는 옵션 |
| 409 `PRODUCT_NOT_ON_SALE` / `OUT_OF_STOCK` | 판매 종료 / 재고 부족 |

### GET /orders

| 파라미터 | 설명 |
|---|---|
| `status` | 주문 상태로 거르기 ([10. 상태값](#10-상태값enum)) |
| `months` | 최근 N개월 (30일 × N). 빼면 전체 |

응답은 `OrderDto` 배열 (최신순).

### GET /orders/{orderNo}

```json
{ "order": { "...": "OrderDto" },
  "payment": { "paymentId": 19, "orderNo": "ORD-20261209-000041", "idempotencyKey": "7b91896d-a457-4330-88fa-a76efc7e4bf1", "amount": 254000,
               "cardLast4": "1111", "status": "SUCCESS", "paidAt": "2026-12-09T03:13:02Z" } }
```

`payment` 는 실패가 아닌 결제를 먼저, 없으면 마지막 시도를 보여준다. 결제 시도가 없으면 `null`.
없는 주문 404 `ORDER_NOT_FOUND`, 남의 주문 403 `FORBIDDEN` (관리자는 모든 주문 조회 가능).

### POST /orders/{orderNo}/cancel

| 현재 상태 | 결과 |
|---|---|
| `ORDERED`, `PAYMENT_FAILED` | `CANCELLED` |
| `PAID`, `PREPARING` | `REFUNDED` — 재고 복원, 성공 결제는 `CANCELLED` 로 |
| 그 외 | 409 `INVALID_ORDER_STATUS` |

응답은 바뀐 `OrderDto`.

### POST /orders/{orderNo}/confirm

`DELIVERED` 주문만 `CONFIRMED` 로 바꾼다. 아니면 409 `INVALID_ORDER_STATUS`. 구매 확정된 상품에만 리뷰를 쓸 수 있다.

### GET /orders/{orderNo}/claim

주문 상세 화면의 교환 · 반품 영역. 본인 주문만 (관리자는 모든 주문).

```json
{ "claim": null, "canRequest": true, "deadline": "2026-12-24T10:55:00Z", "returnFee": 3000,
  "items": [ { "orderItemId": 81, "productId": 3, "productName": "볼트 농구화", "optionId": 12, "optionName": "블랙 / 260",
               "unitPrice": 118000, "quantity": 1,
               "options": [ { "optionId": 13, "name": "블랙 / 270", "stock": 4 } ] } ] }
```

- `canRequest`: `DELIVERED` 이고 배송 완료 후 7일이 지나지 않았고 신청 내역이 없을 때 `true`. `deadline` 은 신청 마감 시각.
- `options`: 교환할 수 있는 옵션 — 같은 상품 · 같은 가격 · 재고 있음 (지금 옵션 포함).
- 신청했으면 `claim` 에 `ClaimDto` (아래).

### POST /orders/{orderNo}/claims

```json
{ "type": "EXCHANGE", "reason": "SIZE", "content": "한 치수 크게 바꿔 주세요",
  "items": [ { "orderItemId": 81, "newOptionId": 13 } ] }
```

| 필드 | 규칙 |
|---|---|
| `type` | `RETURN` 반품 · `EXCHANGE` 교환 |
| `reason` | `CHANGE_OF_MIND` 단순 변심 · `SIZE` 사이즈 · `DEFECT` 불량 · `WRONG_ITEM` 오배송 |
| `content` | 1~500자 |
| `items` | 교환만. 바꿀 품목을 적는다. 적지 않은 품목이나 `newOptionId` 가 빈 품목은 같은 옵션으로 재발송 |

→ 201 `ClaimDto`, 주문은 `CLAIM_REQUESTED` (자동 구매 확정이 멈춤). 본인 주문만 신청할 수 있다 (관리자도 남의 주문은 403 `FORBIDDEN`).
배송 완료가 아니거나, 7일이 지났거나, 이미 신청한 주문(거절 포함, 주문당 1번)은 409 `CLAIM_NOT_ALLOWED`. 교환 옵션이 조건에 맞지 않으면 400 `VALIDATION_ERROR`.

**반품 배송비 (BR-030)**: 반품 + 단순 변심 · 사이즈 사유만 3,000원 (주문 금액 한도). 불량 · 오배송과 교환은 0원. 환불액 = 결제 금액 − 반품 배송비.

`ClaimDto`:

```json
{ "claimId": 7, "orderNo": "ORD-20261217-000409", "memberLoginId": "user1", "orderStatus": "CLAIM_REQUESTED", "orderTotalAmount": 118000,
  "type": "RETURN", "reason": "SIZE", "content": "...", "status": "REQUESTED", "returnFee": 3000,
  "requestedBy": "user1", "requestedAt": "2026-12-17T10:55:00Z", "items": [] }
```

처리 뒤에는 `processedBy` · `processedAt`, 거절이면 `rejectReason`, 반품 완료면 `refundAmount` 가 붙는다.
교환 `items` 항목: `orderItemId`, `productName`, `quantity`, `oldOptionId` · `oldOptionName`, `newOptionId` · `newOptionName`.

### POST /payments

가상 결제. 헤더 `Idempotency-Key` (64자 이하, 결제 시도마다 새 UUID)가 필요하다.

```
POST /payments
Authorization: Bearer <token>
Idempotency-Key: 6f1c2a3e-8b4d-4c2a-9e51-0d7f3b2a1c90

{ "orderNo": "ORD-20261209-000041", "cardNumber": "1111" }
```

| 카드번호 | 결과 |
|---|---|
| `1111` | 성공 → 200 `PaymentDto`, 주문 `PAID`, 재고 차감 |
| `2222` | 거절 → 422 `CARD_DECLINED`, 주문 `PAYMENT_FAILED` (다른 카드로 다시 결제 가능) |
| `3333` | 5초 뒤 성공 (지연 테스트용) |
| 그 밖 | 400 `INVALID_CARD` |

멱등성:

- **같은 키로 다시 보내면** 카드 처리 없이 처음 결과를 그대로 돌려준다 (성공이면 같은 `paymentId`, 거절이면 같은 422).
- 같은 키를 다른 주문에 쓰면 409 `IDEMPOTENCY_KEY_REUSED`.
- 이미 결제된 주문에 **새 키**로 결제하면 409 `ALREADY_PAID`.
- 결제 순간 재고가 모자라면 409 `OUT_OF_STOCK` (주문은 `PAYMENT_FAILED`).

| 그 밖의 오류 | 언제 |
|---|---|
| 400 `VALIDATION_ERROR` | 헤더 없음·64자 초과, `orderNo` 없음 |
| 404 `ORDER_NOT_FOUND` / 403 `FORBIDDEN` | 없는 주문 / 남의 주문 |

---

## 6. 리뷰

| 메서드 | 경로 | 권한 | 설명 | 성공 |
|---|---|---|---|---|
| POST | `/reviews` | 회원 | 리뷰 작성 | 201 |
| GET | `/reviews/me` | 회원 | 내 리뷰 목록 | 200 |
| PATCH | `/reviews/{reviewId}` | 회원 | 리뷰 수정 | 204 |
| DELETE | `/reviews/{reviewId}` | 회원 | 리뷰 삭제 | 204 |

상품별 공개 리뷰 목록은 [`GET /products/{productId}/reviews`](#get-productsproductidreviews).

### POST /reviews

```json
// 요청 — orderItemId 는 GET /orders 의 items[].orderItemId
{ "orderItemId": 77, "rating": 5, "content": "가볍고 편해요. 사이즈도 정사이즈입니다." }

// 201
{ "reviewId": 31, "productId": 2, "orderItemId": 77, "memberLoginId": "user1", "rating": 5,
  "content": "가볍고 편해요. 사이즈도 정사이즈입니다.", "createdAt": "2026-12-09T03:20:00Z", "isHidden": false, "productName": "스위프트 농구화 프로" }
```

| 오류 | 언제 |
|---|---|
| 400 `VALIDATION_ERROR` | `orderItemId` 없음, 평점 1~5 밖, 내용 10~1,000자 밖 |
| 404 `ORDER_ITEM_NOT_FOUND` | 없는 주문 상품 |
| 403 `FORBIDDEN` | 남의 주문 상품 |
| 409 `REVIEW_NOT_ALLOWED` | 주문이 `CONFIRMED` 가 아님 |
| 409 `ALREADY_REVIEWED` | 이 주문 상품에 이미 리뷰가 있음 |

### PATCH /reviews/{reviewId}

`{ "rating": 4, "content": "열 글자 이상 내용" }`. 수정·삭제는 본인 리뷰만 (아니면 403), 없으면 404 `REVIEW_NOT_FOUND`.

리뷰 내용은 서버에서 HTML 을 걸러내지 않고 그대로 저장한다. 화면에 그릴 때 텍스트로 출력해야 한다 (React 는 기본으로 그렇게 한다).

---

## 7. 공지·문의

| 메서드 | 경로 | 권한 | 설명 | 성공 |
|---|---|---|---|---|
| GET | `/notices` | 공개 | 공지 목록 (상단 고정 먼저, 최신순) | 200 |
| GET | `/inquiries/me` | 회원 | 내 1:1 문의 목록 | 200 |
| POST | `/inquiries` | 회원 | 1:1 문의 작성 | 201 |

### GET /notices

`[ { "noticeId": 3, "title": "배송 안내", "content": "...", "isPinned": true, "createdAt": "2026-11-01T00:00:00Z" } ]`

### POST /inquiries

```json
// 요청 — type: ORDER · DELIVERY · PRODUCT · ETC, 제목 2~100자, 내용 10~2,000자, orderNo 는 선택(본인 주문만)
{ "type": "PRODUCT", "title": "사이즈 문의", "content": "270 사이즈 재입고 예정이 있나요?", "orderNo": null }

// 201
{ "inquiryId": 12, "memberId": 2, "memberLoginId": "user1", "type": "PRODUCT", "title": "사이즈 문의",
  "content": "270 사이즈 재입고 예정이 있나요?", "status": "WAITING", "createdAt": "2026-12-09T03:25:00Z" }
```

답변이 달리면 `answer`, `answeredAt` 이 채워지고 `status` 가 `ANSWERED` 가 된다.

---

## 8. 관리자

모두 **관리자** 권한 (`/admin/**`). 일반 회원이 호출하면 403 `FORBIDDEN`. 목록 페이지 크기는 20 고정.

| 메서드 | 경로 | 설명 | 성공 |
|---|---|---|---|
| GET | `/admin/dashboard` | 대시보드 | 200 |
| GET | `/admin/products?q=&categoryId=&status=&page=` | 상품 목록 (페이지) | 200 |
| POST | `/admin/products` | 상품 등록 | 201 |
| PATCH | `/admin/products/{productId}` | 판매 상태 변경 | 204 |
| GET | `/admin/inventory?q=&lowOnly=&page=` | 재고 목록 (페이지) | 200 |
| PATCH | `/admin/inventory/{optionId}` | 재고 수량 지정 | 204 |
| GET | `/admin/inventory/{optionId}/history` | 재고 이력 | 200 |
| GET | `/admin/orders?keyword=&from=&to=&status=&page=` | 주문 목록 (페이지) | 200 |
| PATCH | `/admin/orders/{orderNo}/status` | 주문 상태 변경 | 200 |
| GET | `/admin/members?keyword=&from=&to=&page=` | 회원 목록 (페이지) | 200 |
| PATCH | `/admin/members/{memberId}/status` | 회원 상태 변경 | 204 |
| GET | `/admin/sales?from=&to=` | 매출 통계 | 200 |
| GET | `/admin/inquiries?type=` | 문의 목록 | 200 |
| PATCH | `/admin/inquiries/{inquiryId}/answer` | 문의 답변 | 204 |
| POST | `/admin/notices` | 공지 등록 | 201 |
| PATCH | `/admin/notices/{noticeId}` | 공지 수정 | 200 |
| DELETE | `/admin/notices/{noticeId}` | 공지 삭제 | 204 |
| GET | `/admin/reviews?keyword=` | 리뷰 검색 | 200 |
| PATCH | `/admin/reviews/{reviewId}` | 리뷰 숨김/표시 | 204 |

### GET /admin/dashboard

```json
{
  "productCount": 132, "onSaleCount": 128, "memberCount": 4, "newMembersToday": 0,
  "ordersToday": 3, "salesToday": 267000,
  "recentOrders": [ { "...": "OrderDto" } ],
  "lowStock": [ { "optionId": 51, "productId": 14, "productName": "...", "optionName": "블랙 / M", "stock": 3 } ],
  "lowStockCount": 17,
  "daily": [ { "date": "2026-11-10", "orderCount": 2, "sales": 158000, "refund": 0 } ],
  "pendingShipments": 4, "waitingInquiries": 2
}
```

`daily` 는 오늘까지 최근 30일, `lowStock` 은 재고 10개 이하 옵션.

### GET /admin/products

`q` 는 상품명·상품코드, `status` 는 `ON_SALE`·`STOPPED` (판매 종료 상품도 나온다). `content` 항목은 `ProductSummary` + `totalStock`, `optionCount`.

### POST /admin/products

```json
{
  "name": "테스트 러닝화", "productCode": "SPT-900", "brand": "SPORTIVE", "categoryId": 11, "price": 79000,
  "description": "설명", "status": "ON_SALE",
  "options": [ { "size": "260", "color": "블랙", "stock": 10 }, { "size": "270", "color": "블랙", "stock": 5 } ]
}
```

| 규칙 | |
|---|---|
| `name` | 1~100자 |
| `productCode` | 영문·숫자·하이픈 1~30자, 중복이면 409 `DUPLICATE_PRODUCT_CODE` |
| `brand` | 1~50자 |
| `categoryId` | 중분류(depth 2)만 |
| `price` | 1 ~ 100,000,000 |
| `options` | 1~30개, 사이즈·색상 각 1~20자, 재고 0 이상, 같은 사이즈·색상 중복 불가 |

201 응답은 `ProductSummary`. 옵션마다 재고 이력(`IN`, "신규 등록")이 남는다.

### PATCH /admin/products/{productId}

`{ "status": "STOPPED" }` — 판매 종료하면 목록·장바구니 담기·주문에서 빠진다.

### GET /admin/inventory

`q` 상품명·코드, `lowOnly=true` 면 재고 10개 이하만.

```json
{ "content": [ { "optionId": 8, "productId": 2, "productCode": "SPT-012-00002", "productName": "스위프트 농구화 프로",
                 "size": "250", "color": "화이트", "stock": 33, "status": "ON_SALE" } ], "page": { "...": "" } }
```

### PATCH /admin/inventory/{optionId}

```json
{ "quantity": 40, "reason": "입고" }
```

> **주의:** `quantity` 는 변경량이 아니라 **바꿀 재고 값**이다. `{"quantity": 0}` 을 보내면 재고가 0이 된다.

- `quantity` 0 ~ 1,000,000, `reason` 1~200자 (필수).
- 이력이 남는다: 늘었으면 `IN`, 줄었거나 같으면 `ADJUST`, `changeQty` 는 차이.
- 없는 옵션 404 `OPTION_NOT_FOUND`.

### GET /admin/inventory/{optionId}/history

최신순.

```json
[ { "historyId": 210, "optionId": 8, "changeQty": 2, "afterQty": 33, "type": "CANCEL", "orderNo": "ORD-20261209-000041",
    "createdBy": "admin", "createdAt": "2026-12-09T03:15:00Z" },
  { "historyId": 209, "optionId": 8, "changeQty": -2, "afterQty": 31, "type": "ORDER", "orderNo": "ORD-20261209-000041",
    "createdBy": "user1", "createdAt": "2026-12-09T03:13:02Z" } ]
```

`type`: `IN` 입고·신규 · `ORDER` 결제 차감 · `CANCEL` 환불 복원 · `ADJUST` 관리자 조정. 조정 이력에는 `reason` 이 있다.

### GET /admin/orders

| 파라미터 | 설명 |
|---|---|
| `keyword` | 주문번호·주문자 아이디 |
| `from`, `to` | 주문일 `YYYY-MM-DD` (서울 기준, 양 끝 포함) |
| `status` | 주문 상태 |

`content` 는 `OrderDto` 목록.

### PATCH /admin/orders/{orderNo}/status

`{ "status": "PREPARING" }` → 200 바뀐 `OrderDto`.

| 현재 | 바꿀 수 있는 상태 |
|---|---|
| `PAID` | `PREPARING` (운송장 번호 `SPT` + 숫자 발급), `REFUNDED` |
| `PREPARING` | `SHIPPING`, `REFUNDED` |
| `SHIPPING` | `DELIVERED` |

이 표 밖의 변경은 409 `INVALID_ORDER_STATUS`. `REFUNDED` 는 고객 취소와 같이 재고를 복원하고 결제를 취소한다.
`CLAIM_REQUESTED` · `RETURNING` 주문은 여기서 바꿀 수 없고 클레임 처리(`PATCH /admin/claims/{claimId}`)로만 바뀐다.

### GET /admin/claims · PATCH /admin/claims/{claimId}

목록은 `status` (`REQUESTED` · `APPROVED` · `REJECTED` · `COMPLETED`)로 거르고 `content` 는 `ClaimDto` (신청 최신순).

처리: `{ "action": "APPROVE" }` → 200 `ClaimDto`.

| `action` | 신청 상태 | 결과 |
|---|---|---|
| `APPROVE` | `REQUESTED` → `APPROVED` | 주문 `RETURNING` (회수 중) |
| `REJECT` | `REQUESTED` → `REJECTED` | `rejectReason` 1~200자 필수. 주문 `DELIVERED` 로 돌아가고 남은 구매 확정 기간이 이어진다 |
| `COMPLETE` (반품) | `APPROVED` → `COMPLETED` | 주문 `REFUNDED` — 재고 복원, 결제 취소, `refundAmount` 기록 |
| `COMPLETE` (교환) | `APPROVED` → `COMPLETED` | 옛 옵션 재고 복원 · 새 옵션 차감(재고 이력 "교환 회수 · 교환 발송"), 새 운송장, 주문 `PREPARING` → 다시 배송. 새 옵션 재고가 없으면 409 `OUT_OF_STOCK` |

상태가 맞지 않으면 409 `INVALID_CLAIM_STATUS`, 없는 신청 404 `CLAIM_NOT_FOUND`. 처리할 때마다 회원 알림함에 `CLAIM` 알림이 간다.

### GET /admin/audit-logs

관리자 작업 로그 (ADM-009 · ADM-010, BR-032). 최신순.

| 파라미터 | 설명 |
|---|---|
| `from`, `to` | `YYYY-MM-DD` (서울 기준). 기본 최근 30일, 최대 366일, 거꾸로면 400 `VALIDATION_ERROR` |
| `admin` | 작업자 아이디 |
| `targetType` | `PRODUCT` · `STOCK` · `ORDER` · `CLAIM` · `MEMBER` · `COUPON` · `POINT` |
| `targetId` | 대상 ID (상품 번호, 옵션 번호, 주문번호 등) |

```json
{ "logId": 120, "adminLoginId": "admin", "action": "STOCK_ADJUST", "targetType": "STOCK", "targetId": "12",
  "summary": "재고 변경: 볼트 농구화 (블랙 / 260) — 입고", "before": { "stock": 0 }, "after": { "stock": 5 },
  "createdAt": "2026-12-17T10:55:00Z" }
```

`action`: `PRODUCT_CREATE` · `PRODUCT_STATUS` · `STOCK_ADJUST` · `ORDER_STATUS` · `CLAIM_APPROVE` · `CLAIM_REJECT` · `CLAIM_COMPLETE` · `MEMBER_STATUS` · `COUPON_CREATE` · `COUPON_UPDATE` · `COUPON_ISSUE` · `POINT_GRANT` · `POINT_REVOKE`.
작업과 같은 트랜잭션에 기록하므로 실패한 작업은 남지 않고, 값이 그대로인 변경도 남기지 않는다. 로그는 DB 트리거로 수정 · 삭제가 막혀 있고 조회 API 만 있다.

### GET /admin/members

`keyword` 아이디·이름, `from`·`to` 가입일. `content` 항목은 `member` 필드 + `orderCount`, `totalPaid`.

### PATCH /admin/members/{memberId}/status

`{ "status": "SUSPENDED" }` (`ACTIVE`·`SUSPENDED`·`WITHDRAWN`). 본인 계정은 409 `INVALID_MEMBER_STATUS`, 없는 회원 404 `MEMBER_NOT_FOUND`.
정지된 회원은 로그인할 수 없다 (403 `MEMBER_SUSPENDED`).

### GET /admin/sales

`from`, `to` 필수 (`YYYY-MM-DD`). `from ≤ to`, 최대 366일. 어기면 400 `VALIDATION_ERROR`.

```json
{
  "daily":   [ { "date": "2026-12-09", "orderCount": 3, "sales": 267000, "refund": 89000 } ],
  "monthly": [ { "month": "2026-12", "orderCount": 21, "sales": 1870000, "refund": 178000 } ],
  "topProducts": [ { "productId": 1, "productName": "클래식 러닝화 EVO", "quantity": 50, "amount": 6650000 } ],
  "byCategory":  [ { "categoryId": 1, "name": "운동화", "quantity": 223, "amount": 26930000 } ]
}
```

`topProducts` 는 최대 20개, `byCategory` 는 대분류별·금액 내림차순. 매출·환불은 그 날짜에 결제·환불된 금액이다.

### GET /admin/inquiries · PATCH /admin/inquiries/{inquiryId}/answer

목록은 `type` 으로 거를 수 있고 `InquiryDto` 배열을 준다. 답변: `{ "answer": "다음 주 재입고 예정입니다." }` (2~2,000자) → 204. 없는 문의 404 `INQUIRY_NOT_FOUND`.

### POST · PATCH · DELETE /admin/notices

```json
{ "title": "배송 안내", "content": "연말 배송이 지연될 수 있습니다.", "isPinned": true }
```

제목 1~100자, 내용 필수. 등록 201 / 수정 200 (`NoticeDto`), 삭제 204. 없는 공지 404 `NOTICE_NOT_FOUND`.

### GET /admin/reviews · PATCH /admin/reviews/{reviewId}

목록은 `keyword` (내용·상품명·작성자 아이디)로 찾고, 숨김 리뷰도 포함한다 (작성자 아이디 전체 노출). 숨김: `{ "isHidden": true }` → 204. 숨긴 리뷰는 상품 리뷰 목록에서 빠진다.

---

## 9. 오류 코드

| HTTP | 코드 | 뜻 |
|---|---|---|
| 400 | `VALIDATION_ERROR` | 입력값·요청 형식 오류, 필수 헤더 없음 |
| 400 | `INVALID_CARD` | 테스트 카드번호가 아님 |
| 400 | `INVALID_PASSWORD` | 현재 비밀번호 틀림 |
| 401 | `UNAUTHORIZED` | 토큰 없음·잘못됨 |
| 401 | `TOKEN_EXPIRED` | Access 토큰 만료 → `/auth/refresh` |
| 401 | `REFRESH_TOKEN_INVALID` | Refresh 토큰 없음·만료·폐기·재사용 |
| 401 | `INVALID_CREDENTIALS` | 로그인 실패 |
| 403 | `FORBIDDEN` | 권한 없음, 남의 주문·리뷰 |
| 403 | `MEMBER_SUSPENDED` | 정지 회원 로그인 |
| 404 | `NOT_FOUND` | 없는 API 경로 (토큰 없이 부르면 401 이 먼저 온다) |
| 404 | `PRODUCT_NOT_FOUND` · `OPTION_NOT_FOUND` · `CART_ITEM_NOT_FOUND` · `ORDER_NOT_FOUND` · `ORDER_ITEM_NOT_FOUND` · `REVIEW_NOT_FOUND` · `INQUIRY_NOT_FOUND` · `NOTICE_NOT_FOUND` · `MEMBER_NOT_FOUND` · `CLAIM_NOT_FOUND` | 해당 데이터 없음 |
| 405 | `METHOD_NOT_ALLOWED` | 지원하지 않는 메서드 |
| 409 | `DUPLICATE_LOGIN_ID` · `DUPLICATE_EMAIL` · `DUPLICATE_PRODUCT_CODE` | 중복 |
| 409 | `PRODUCT_NOT_ON_SALE` | 판매 종료 상품 |
| 409 | `OUT_OF_STOCK` | 재고 부족 |
| 409 | `CART_QUANTITY_LIMIT` · `CART_LIMIT_EXCEEDED` | 장바구니 한도 (옵션당 99개, 50품목) |
| 409 | `INVALID_ORDER_STATUS` | 현재 주문 상태에서 할 수 없는 처리 |
| 409 | `CLAIM_NOT_ALLOWED` | 교환 · 반품 신청 불가 (배송 완료 아님, 7일 지남, 이미 신청) |
| 409 | `INVALID_CLAIM_STATUS` | 현재 신청 상태에서 할 수 없는 처리 |
| 409 | `ALREADY_PAID` | 이미 결제된 주문 |
| 409 | `IDEMPOTENCY_KEY_REUSED` | 결제 키를 다른 주문에 재사용 |
| 409 | `REVIEW_NOT_ALLOWED` · `ALREADY_REVIEWED` | 구매 확정 전 / 이미 작성 |
| 409 | `HAS_ACTIVE_ORDERS` | 진행 중 주문이 있어 탈퇴 불가 |
| 409 | `INVALID_MEMBER_STATUS` | 본인 계정 상태 변경 |
| 409 | `CONFLICT` | 동시 요청 등으로 데이터 충돌 — 다시 시도 |
| 422 | `CARD_DECLINED` | 카드 승인 거절 |
| 423 | `LOGIN_LOCKED` | 로그인 잠금 (10분) |
| 500 | `INTERNAL_ERROR` | 서버 오류 — `traceId` 로 로그 확인 |

---

## 10. 상태값(enum)

### 주문 상태 `OrderStatus`

| 값 | 뜻 | 다음 상태 |
|---|---|---|
| `ORDERED` | 주문 완료, 결제 대기 | `PAID`(결제), `PAYMENT_FAILED`(결제 실패), `CANCELLED`(고객 취소) |
| `PAYMENT_FAILED` | 결제 실패 | `PAID`(재결제), `CANCELLED` |
| `PAID` | 결제 완료 | `PREPARING`(관리자), `REFUNDED`(고객·관리자) |
| `PREPARING` | 배송 준비, 운송장 발급 | `SHIPPING`(관리자), `REFUNDED`(고객·관리자) |
| `SHIPPING` | 배송 중 | `DELIVERED`(관리자) |
| `DELIVERED` | 배송 완료 | `CONFIRMED`(고객 구매 확정 · 7일 뒤 자동), `CLAIM_REQUESTED`(교환 · 반품 신청, 7일 이내) |
| `CLAIM_REQUESTED` | 교환 · 반품 접수 — 자동 확정 멈춤 | `RETURNING`(승인), `DELIVERED`(거절) |
| `RETURNING` | 회수 중 | `REFUNDED`(반품 완료), `PREPARING`(교환 완료 → 재발송) |
| `CONFIRMED` | 구매 확정 — 리뷰 작성 가능 | — |
| `CANCELLED` | 결제 전 취소 | — |
| `REFUNDED` | 환불 완료 — 재고 복원 | — |

### 그 밖

| 이름 | 값 |
|---|---|
| 결제 `Payment.status` | `SUCCESS` · `FAILED` · `CANCELLED`(환불됨) |
| 상품 `Product.status` | `ON_SALE` · `STOPPED` |
| 회원 `role` | `USER` · `ADMIN` |
| 회원 `status` | `ACTIVE` · `SUSPENDED` · `WITHDRAWN` |
| 문의 `type` | `ORDER` · `DELIVERY` · `PRODUCT` · `ETC` |
| 문의 `status` | `WAITING` · `ANSWERED` |
| 재고 이력 `type` | `IN` · `ORDER` · `CANCEL` · `ADJUST` |
| 교환 · 반품 `type` · `reason` · `status` | `RETURN` · `EXCHANGE` / `CHANGE_OF_MIND` · `SIZE` · `DEFECT` · `WRONG_ITEM` / `REQUESTED` · `APPROVED` · `REJECTED` · `COMPLETED` |

## 테스트 계정 (시드 데이터)

비밀번호는 모두 `Test1234!` (설정 `sportive.seed.test-password`).

| 아이디 | 권한 | 상태 |
|---|---|---|
| `admin` | ADMIN | ACTIVE |
| `user1`, `user2` | USER | ACTIVE |
| `user3` | USER | SUSPENDED |
