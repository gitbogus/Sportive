# SPORTIVE Playwright E2E (Python)

기획서 **6장 자동화 테스트 설계서**의 시나리오를 Playwright for Python + pytest 로 자동화한다.

| ID | 단계 | 검증 포인트 | 파일 |
|---|---|---|---|
| TC-001 | 관리자 로그인 | 관리자 대시보드 진입 | [`e2e/test_tc_001_admin_login.py`](e2e/test_tc_001_admin_login.py) |
| TC-002 | 상품 신규 등록 | 목록에 노출, DB 저장 | [`e2e/test_tc_002_product_create.py`](e2e/test_tc_002_product_create.py) |
| TC-003 | 상품 옵션 및 재고 등록 | 옵션 2개, 재고 각 100개 | [`e2e/test_tc_003_product_options_stock.py`](e2e/test_tc_003_product_options_stock.py) |
| TC-004 | 일반회원 로그인 | 헤더에 회원명 표시 | [`e2e/test_tc_004_member_login.py`](e2e/test_tc_004_member_login.py) |
| TC-005 | 상품 검색 및 상세 조회 | 등록한 상품이 검색됨 | [`e2e/test_tc_005_product_search_detail.py`](e2e/test_tc_005_product_search_detail.py) |
| TC-006 | 장바구니에 상품 추가 | 배지 수량 증가 | [`e2e/test_tc_006_add_to_cart.py`](e2e/test_tc_006_add_to_cart.py) |
| TC-007 | 주문서 작성 | 금액·배송비 정확 | [`e2e/test_tc_007_checkout_amount.py`](e2e/test_tc_007_checkout_amount.py) |
| TC-008 | 가상 결제 성공 (1111) | 주문 완료 화면, 주문번호 표시 | [`e2e/test_tc_008_payment_success.py`](e2e/test_tc_008_payment_success.py) |
| TC-009 | 주문 데이터 생성 확인 | API/DB로 주문·상세·결제 확인 | [`e2e/test_tc_009_order_data.py`](e2e/test_tc_009_order_data.py) |
| TC-010 | 재고 차감 확인 | 100 → 주문 수량만큼 감소 | [`e2e/test_tc_010_stock_decrease.py`](e2e/test_tc_010_stock_decrease.py) |
| TC-301 | 찜 추가·해제 | 하트·찜 수, 마이페이지 찜 목록 | [`e2e/test_tc_301_wishlist.py`](e2e/test_tc_301_wishlist.py) |
| TC-302 | 재입고 알림 | 입고 시 알림 배지·알림함 | [`e2e/test_tc_302_restock_alert.py`](e2e/test_tc_302_restock_alert.py) |
| TC-305 | 검색 자동완성 | 2자 이상 추천, 키보드로 이동 | [`e2e/test_tc_305_search_suggest.py`](e2e/test_tc_305_search_suggest.py) |
| TC-306 | 배송 상태 일괄 변경 | 성공·실패 건수와 사유 | [`e2e/test_tc_306_bulk_shipping.py`](e2e/test_tc_306_bulk_shipping.py) |
| TC-307 | 반품 신청 ~ 환불 | 반품 배송비 차감 환불, 재고 복원 | [`e2e/test_tc_307_return_refund.py`](e2e/test_tc_307_return_refund.py) |
| TC-308 | 토큰 자동 갱신 | Access 토큰이 통하지 않아도 로그아웃되지 않음 | [`e2e/test_tc_308_token_refresh.py`](e2e/test_tc_308_token_refresh.py) |
| TC-309 | 모바일 375px | 가로 스크롤 없음, 메뉴 정리 | [`e2e/test_tc_309_mobile_layout.py`](e2e/test_tc_309_mobile_layout.py) |
| TC-311 | 최근 본 상품 | 본 순서대로 표시, 판매 종료 제외, 삭제 | [`e2e/test_tc_311_recently_viewed.py`](e2e/test_tc_311_recently_viewed.py) |
| TC-312 | 관리자 작업 로그 | 변경 전 → 후 기록, 필터, 수정 · 삭제 불가 | [`e2e/test_tc_312_audit_log.py`](e2e/test_tc_312_audit_log.py) |

각 TC 가 확인하는 것:

- **TC-001** `/login` 에서 관리자로 로그인 → 로그인 API 200·권한 `ADMIN` → `/admin` 대시보드, 관리자 메뉴 9개("대시보드" 선택), 대시보드 API 200 과 운영 현황 카드·최근 주문·재고 부족 영역.
- **TC-002** 상품 관리 → 상품 등록 창에 입력 → 등록 API 201·안내 메시지 → 상품 코드로 검색하면 한 줄(코드·이름·브랜드·카테고리·가격·옵션 수/총재고·판매 상태) → 상품 API 와 DB(`product`·`product_option`·`inventory_history` 입고)에 입력값 그대로.
- **TC-003** 상품 등록 창에서 `+ 옵션 추가` 로 옵션 2개(재고 100씩) 등록 → 상품 목록 `2 / 200` → 재고 관리 화면에 옵션 2줄(재고 100·정상), 이력 `입고 +100 → 100` → 상품 API·DB 옵션 재고 100.
- **TC-004** 전용 회원으로 로그인 → 로그인 API 200·권한 `USER` → 메인 이동, 헤더에 `회원명님`·로그아웃(로그인·관리자 링크 없음), 새로고침해도 유지.
- **TC-005** 헤더 검색창에 고유 접미어로 검색 → 검색 결과 1개(이름·가격) → 상세 화면에 이름·브랜드·가격·상품 코드, 색상·사이즈 선택지, 옵션별 재고(`재고 100개`, `품절 임박 · 5개 남음`), 없는 조합은 비활성.
- **TC-006** 상세에서 옵션을 골라 담기 → 담기 API 201·안내 메시지, 배지 0 → 1 → (다른 옵션) 2 → (같은 옵션 다시) 2 그대로 → 장바구니 화면·API 에 옵션별 수량(3개·1개)과 금액.
- **TC-007** 장바구니 → 주문서. 배송비 경계값 두 경우(49,000원 → 배송비 3,000원 / 50,000원 → 무료)에서 장바구니 화면, 주문서 미리보기 API, 주문서 화면의 상품 금액·배송비·최종 금액·결제 버튼이 모두 같다. 주문자 정보는 회원 정보로 채워진다.
- **TC-008** 장바구니 → 주문서 → 배송지·카드 `1111` → 주문 API 201·결제 API 200(`SUCCESS`, 금액 일치) → `/orders/{주문번호}/complete` 에 주문번호(`ORD-YYYYMMDD-NNNNNN`)·결제 금액 → 장바구니 배지 0.
- **TC-009** 상세에서 바로 구매로 결제 → 주문 상세 API(상태 `PAID`, 금액·배송지·주문 상품·상태 이력·결제 `SUCCESS`/`1111`), 내 주문 목록, 관리자 주문 목록 → DB `orders`·`order_item`·`payment`·`order_status_history`.
- **TC-010** 재고 100 옵션 3개 결제 → 결제 전에는 재고 그대로 → 결제 후 주문한 옵션만 97(다른 옵션 100) → 재고 이력 `ORDER -3 → 97`(주문번호) → 상품 상세 화면 `재고 97개` → 관리자 재고 관리 화면 97·이력 `차감(주문)`.
- **TC-301** 비회원이 상세에서 하트 → 로그인 화면 → 로그인 후 상세로 복귀 → 찜 API 200·하트 채움·찜 수 1 → 목록 카드 하트도 채움 → 마이페이지 "찜한 상품"에서 삭제하면 빈 목록 → API·DB 찜 0.
- **TC-302** 품절 옵션(260) 선택 → 재입고 알림 신청 201·"알림 신청됨" (재고 있는 옵션엔 버튼 없음) → 관리자 재고 관리 "알림 대기 1명" → 재고 0 → 5 → 회원 헤더 알림 배지 1 → 알림 클릭 → 상품 상세·배지 사라짐 → 다시 품절·입고해도 알림 늘지 않음 → DB 신청 `NOTIFIED`·알림 읽음.
- **TC-305** 1자 입력은 추천 없음 → 2자 이상이면 두 상품 추천(일치 부분 강조) → ↓↓ Enter 로 두 번째 상품 상세 → 같은 검색어를 다시 입력하고 바로 Enter 면 검색 결과 2개.
- **TC-306** 회원 주문 3건(결제 2·미결제 1) → 관리자 주문 관리에서 전체 선택 → "배송 준비" 일괄 변경 → 성공 2·실패 1(`INVALID_ORDER_STATUS`)·실패 주문만 선택 남음 → 목록·주문 API 상태 `PREPARING`·운송장 번호.
- **TC-307** 배송 완료 주문 상세에 "교환/반품 신청" · 신청 마감 시각 → 단순 변심 반품(내용은 한 글자씩 입력) · 예상 환불 금액 = 결제액 − 3,000원 → 주문 "교환·반품 접수", 구매 확정 버튼 사라짐 → 관리자 주문 관리 · 클레임 탭에서 승인 → 회수 완료 → 회원 화면 환불 금액 · 주문 `REFUNDED` → 재고 원래대로.
- **TC-308** 로그인 → Refresh 토큰은 HttpOnly 쿠키(JS 에서 안 보임, 경로 `/api/v1/auth`) → Access 토큰을 통하지 않는 값으로 바꾸고 마이페이지 이동 → 로그아웃되지 않고 화면 정상, 여러 요청이 한꺼번에 401 이어도 갱신 요청은 1번, 쿠키 회전 → "모든 기기에서 로그아웃" → 로그인 화면, 쓰던 Refresh 토큰으로 갱신 401.
- **TC-309** 375px 화면에서 메인·목록·장바구니·마이페이지 탭·고객센터 가로 스크롤 없음 → 헤더 회원 메뉴는 숨겨지고 ☰ 메뉴 안에 → 마이페이지 탭 한 줄 → 적립금 내역 카드형(머리글 숨김, 칸마다 이름표).
- **TC-311** 기록이 없으면 메인에 "최근 본 상품" 없음 → 상품 3개 상세 보기 → 메인에 최근 본 순서대로(다시 보면 맨 앞) → 판매 종료 상품은 빠짐 → 마이페이지 탭에서 개별 · 전체 삭제 → 메인 영역 다시 숨김. 서버에는 저장하지 않음(브라우저 저장소).
- **TC-312** 관리자 재고 관리 화면에서 재고 7 → 12 → 작업 로그에 작업자 · 대상 · 변경 전 → 후 → 대상 유형 · 대상 ID 필터 → 실패한 작업(재고 음수)은 기록 없음 → 로그 수정 · 삭제 화면 · API 없음(404 · 405).

### 테스트 데이터 (기획서 6-4 독립성)

TC 들은 서로의 결과에 기대지 않는다. 각 테스트가 필요한 데이터를 API 로 직접 만들고, 확인하려는 단계만 화면으로 진행한다. 그래서 하나만 골라 실행해도 된다 (`-k tc_008`).

- 접미어: `서울 날짜 + 임의 6자` (예: `20261210ab12cd`). 상품 코드 `E2E-20261210AB12CD`, 상품명 `E2E 러닝화 20261210ab12cd`, 회원 아이디 `e2e20261210ab12cd`.
- TC-004 부터는 테스트마다 **새 회원을 가입**시켜 쓴다 (빈 장바구니에서 시작, 시드 계정의 장바구니·주문을 건드리지 않는다).
- 테스트가 만든 상품은 끝나면 **판매 중지**해서 쇼핑몰 목록에 쌓이지 않게 한다. 회원·주문·상품 데이터 자체는 DB 에 남는다.
- 공통 도구는 [`support.py`](support.py) (API 호출·DB 조회·상품 등록 창·주문서 입력), 픽스처는 [`conftest.py`](conftest.py) (`admin_api`, `member`, `make_product`, `db`).

### DB 확인

TC-002·003·009·010·301·302 는 API 확인에 더해 PostgreSQL 을 직접 조회한다 (`pg8000`).
비밀번호는 환경 변수 `DB_PASSWORD`, 없으면 `backend/src/main/resources/application-local.yml` 의 값을 쓴다.
둘 다 없으면 경고를 남기고 DB 확인만 건너뛴다 (API 확인은 그대로 한다).

## 준비 (처음 한 번)

Python 3.10 이상이 필요하다. 이 폴더에 가상 환경을 만들고 패키지를 설치한다.

```powershell
cd test/playwright
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
```

로컬에서는 PC에 설치된 **Chrome** 으로 실행하므로 브라우저를 따로 내려받지 않아도 된다.
다만 실패한 테스트의 영상을 남기려면 ffmpeg 가 필요하다 (없으면 모든 테스트가 시작 전에 실패한다): `.\.venv\Scripts\playwright.exe install ffmpeg`

## 실행

백엔드(8080)와 프론트엔드(5173)를 먼저 실행한다 (`backend/README.md`, `frontend/README.md`).

```powershell
cd test/playwright
.\.venv\Scripts\python.exe -m pytest
```

- 화면을 보면서 실행: `.\.venv\Scripts\python.exe -m pytest --headed`
- 천천히 보기: `--headed --slowmo 500` (동작마다 0.5초 대기)
- 테스트 하나만: `.\.venv\Scripts\python.exe -m pytest -k tc_001`
- 실패하면 스크린샷·영상·trace 가 `test-results/` 에 남는다. trace 보기: `.\.venv\Scripts\playwright.exe show-trace test-results\...\trace.zip`
- 가상 환경을 켜 두면(`.\.venv\Scripts\Activate.ps1`) 그냥 `pytest` 로 실행할 수 있다.

## 환경 변수

| 이름 | 기본값 | 설명 |
|---|---|---|
| `BASE_URL` | `http://localhost:5173` | 화면 주소 (`--base-url` 로도 지정) |
| `ADMIN_LOGIN_ID` | `admin` | 관리자 아이디 (시드 계정) |
| `TEST_PASSWORD` | `Test1234!` | 시드 계정 비밀번호 (backend 설정 `sportive.seed.test-password`) |
| `PW_CHANNEL` | 로컬 `chrome`, CI `chromium` | `chrome`·`msedge` 설치된 브라우저, `chromium` 내려받은 브라우저 (`--browser-channel` 이 있으면 그것이 우선) |
| `DB_PASSWORD` | `application-local.yml` 의 값 | DB 확인용 PostgreSQL 비밀번호 |
| `DB_HOST`·`DB_PORT`·`DB_NAME`·`DB_USERNAME` | `localhost`·`5432`·`sportive`·`postgres` | DB 접속 정보 |

CI(`CI` 환경 변수가 있을 때)는 Playwright 의 Chromium 을 쓴다: `playwright install --with-deps chromium` 후 실행.
이 PC(Windows 10)에서는 내려받은 Chromium 159 의 화면 모드가 "side-by-side configuration" 오류로 실행되지 않아 로컬 기본값을 설치된 Chrome 으로 두었다.

## 작성 규칙

- 셀렉터는 `get_by_role` / `get_by_label` → `get_by_test_id` 순서로 쓰고, CSS 클래스나 텍스트 위치에 의존하지 않는다 (기획서 3-5).
- `data-testid` 형식은 `화면-요소-종류` (예: `admin-dashboard-sales-today`).
- 데이터에 따라 바뀌는 값(매출액 등)은 값 대신 형식만 확인한다.
- 파일 이름은 `test_tc_<번호>_<내용>.py`, 공통 설정은 [`conftest.py`](conftest.py).
