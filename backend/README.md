# SPORTIVE 쇼핑몰 Spring Boot 백엔드

SPORTIVE 가상 스포츠 쇼핑몰의 REST API 서버 (`/api/v1`).

Spring Boot 4.2 · Java 21 · Spring Data JPA · Spring Security(JWT) · Flyway · PostgreSQL

## 준비

1. PostgreSQL에 DB를 만든다.
   ```sql
   CREATE DATABASE sportive ENCODING 'UTF8' TEMPLATE template0;
   ```
2. `src/main/resources/application-local.example.yml`을 `application-local.yml`로 복사하고 postgres 비밀번호를 넣는다. 이 파일은 git에서 제외된다. 환경변수 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`로도 지정할 수 있다.

## 실행

```powershell
cd backend
.\gradlew.bat bootRun     # http://localhost:8080/api/v1
```

처음 실행하면 Flyway가 스키마(`db/migration/V1__init.sql`)를 만들고, DB가 비어 있으면 `DataSeeder`가 테스트 데이터를 넣는다.
시드 데이터는 회원 60명, 가상 상품 240개, 최근 30일 주문 약 280건, 공지·문의·리뷰다.

| 설정 | 기본값 | 설명 |
|---|---|---|
| `JWT_SECRET` | 로컬 개발용 값 | 운영에서는 반드시 32바이트 이상 비밀값으로 교체 |
| `SEED_ENABLED` | `true` | 빈 DB에 시드 데이터 생성 |
| `SEED_TEST_PASSWORD` | `Test1234!` | 시드 계정 공통 비밀번호 |

### 테스트 계정 (시드)

| 아이디 | 역할 | 비고 |
|---|---|---|
| `admin` | 관리자 | |
| `user1` | 회원 | 주소·주문(구매 확정·배송 완료·배송 중·결제 완료) 보유 |
| `user2` | 회원 | |
| `user3` | 회원 | 정지 회원 (로그인 시 403) |
| `member005`~`member060` | 회원 | 더미 주문자 |

### 테스트 카드번호 (가상 결제)

`1111` 성공 · `2222` 승인 거절(422 `CARD_DECLINED`) · `3333` 5초 지연 후 성공 · 그 외 400 `INVALID_CARD`

### 데이터 초기화

```powershell
psql -U postgres -c "DROP DATABASE sportive;" -c "CREATE DATABASE sportive ENCODING 'UTF8' TEMPLATE template0;"
```
다시 실행하면 스키마와 시드 데이터가 새로 만들어진다.

## API 명세

엔드포인트·요청·응답·오류 코드: [`../docs/API.md`](../docs/API.md)

## API 테스트 (Postman)

[`../postman/Sportive.postman_collection.json`](../postman/Sportive.postman_collection.json) — 요청 139개, 검사 335개.

1. Postman 데스크톱 앱에서 **Import** 로 위 파일을 연다 (localhost 를 부르므로 웹 Postman 은 Desktop Agent 가 필요하다).
2. 백엔드를 실행한 상태에서 `Sportive` 컬렉션을 **Run** 한다. 순서를 바꾸지 말 것 — 앞 요청이 저장한 토큰·주문번호·결제 ID 를 뒤 요청이 쓴다.

| 폴더 | 확인 내용 |
|---|---|
| 1. 상품 조회 | 카테고리·브랜드·목록(정렬·필터)·검색어 검증·상세·404 |
| 2. 인증 | 토큰 없음 401, 비밀번호 오류, 정지 회원 403, 로그인, 일반 회원의 관리자 API 403 |
| 3. 장바구니 | 비우기, 담기, 최대 수량 초과 409 |
| 4. 주문·결제 | 주문서, 입력 오류, 받는 분 한글만, 주문, 카드 오류·거절, 같은 멱등성 키 재요청, 성공, 이중 결제 409, 재고 차감·복원, 취소(환불) |
| 5. 리뷰·문의 | 리뷰 길이 검증, 작성, 중복 409, 구매 확정 전 409, 공개 목록 마스킹, 1:1 문의 |
| 6~7. 관리자 | 대시보드, 상품·재고·주문·회원·매출·문의·공지·리뷰 관리, 잘못된 상태 전이 409 |
| 8. 쿠폰 | 쿠폰 생성 검증, 지급·중복 지급, 코드 등록(없는 코드·중복·수량 소진), 주문서 적용(최소 주문 금액·최대 할인), 남의 쿠폰 404, 할인액 서버 계산, 결제 시 사용·재사용 409, 같은 쿠폰 주문 2개 중 늦게 결제한 쪽 실패(BR-017), 환불 시 복구, 중지 |
| 9. 적립금 | 조회, 관리자 지급·회수(사유 필수·권한), 미리보기 100원 단위 내림·한도, 주문 생성 검증(100원 단위·카드 결제 1,000원 이상·잔액 부족), 주문 생성 시 미차감 → 결제 시 차감(BR-016), 결제 전 잔액이 줄면 결제 실패(BR-017), 환불 시 복구(BR-019), 구매 확정 1% 적립·중복 적립 없음(BR-020) |
| 10. 정리 | 테스트 리뷰 삭제 |

여러 번 실행해도 된다: 만든 주문은 취소·환불되어 재고가 원래대로 돌아오고, 리뷰는 마지막에 지운다. 실행할 때마다 환불 완료 주문 2건과 1:1 문의 1건이 남는다.
주의: 관리자 재고 조정(`PATCH /admin/inventory/{optionId}`)의 `quantity` 는 변경량이 아니라 **바꿀 재고 값**이다.

## 구조 (`com.sportive`)

| 패키지 | 내용 |
|---|---|
| `common` | 오류 응답(`ApiException`, `GlobalExceptionHandler`), 업무 규칙·검증(`Rules`), 페이지 응답 |
| `security` | JWT 발급·검증, 인증 필터, 권한 설정 (`/admin/**`는 ADMIN만) |
| `member` | 로그인(5회 실패 시 10분 잠금), 회원가입, 내 정보·주소·비밀번호·탈퇴 |
| `product` | 카테고리, 상품 검색(필터·정렬·페이지), 상세, 공개 리뷰 |
| `cart` | 장바구니 (옵션당 최대 99개, 최대 50품목, 재고 검사) |
| `order` | 주문 생성(금액은 서버 계산), 결제(멱등성 키), 취소·환불, 구매 확정, 상태 전이 |
| `inventory` | 재고 차감·복원(옵션 ID 순 행 잠금)과 재고 이력 |
| `review` | 구매 확정 상품 리뷰 작성·수정·삭제, 관리자 숨김 |
| `board` | 공지사항, 1:1 문의 |
| `admin` | 대시보드·매출 집계 SQL, 상품·재고·주문·회원 관리 |
| `seed` | 빈 DB용 시드 데이터 |

## 주요 규칙

- 오류 응답: `{ code, message, status, traceId, errors[] }`
- 결제 성공과 재고 차감은 한 트랜잭션이다. 재고가 부족하면 결제 실패로 기록하고 409 `OUT_OF_STOCK`을 돌려준다.
- 같은 `Idempotency-Key`로 다시 결제를 요청하면 처음 결과를 그대로 돌려준다.
- 매출 = 결제 금액(주문일 기준) − 환불 금액(환불일 기준), Asia/Seoul 날짜 기준, `e2e_` 테스트 계정 주문은 제외한다.
