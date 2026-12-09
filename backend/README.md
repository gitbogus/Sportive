# SPORTIVE Backend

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
